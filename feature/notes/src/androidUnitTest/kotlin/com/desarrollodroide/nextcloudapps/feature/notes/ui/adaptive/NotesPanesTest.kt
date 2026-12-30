package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldDefaults
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.layout.PaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldDestinationItem
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldRole
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldState
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldValue
import androidx.compose.material3.adaptive.layout.calculateThreePaneScaffoldValue
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.ThreePaneScaffoldNavigator
import com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive.NotesDetailPaneContent.NoteDetail
import com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive.NotesDetailPaneContent.NotesList
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NotesListStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalMaterial3AdaptiveApi::class, ExperimentalCoroutinesApi::class)
class NotesPanesTest {

    private val notes = listOf(Note(id = 1, title = "One"), Note(id = 2, title = "Two"))

    private fun TestScope.panes(
        layout: NotesLayout,
        vararg opened: NotesDetailPaneContent,
        isEditing: Boolean = false
    ) = NotesPanes(
        navigator = FakeNavigator(opened.toList()),
        scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler)),
        layout = layout,
        isEditing = isEditing
    )

    /** What is on top of the entry pane. */
    private val NotesPanes.opened get() = (navigator as FakeNavigator).history.drop(1).map { it.contentKey }

    // region Filters

    @Test
    fun `with two panes a filter moves nothing or takes the editor out`() {
        assertEquals(FilterStep.STAY, stepOnFilter(NotesLayout.TWO_PANES, isInEditor = false))
        assertEquals(FilterStep.LEAVE_EDITOR, stepOnFilter(NotesLayout.TWO_PANES, isInEditor = true))
    }

    @Test
    fun `on a phone a filter opens the list`() {
        assertEquals(FilterStep.OPEN_LIST, stepOnFilter(NotesLayout.SIDEBAR, isInEditor = false))
    }

    @Test
    fun `with two panes the filters that are tapped leave nothing to go back through`() = runTest {
        val panes = panes(NotesLayout.TWO_PANES)

        listOf("Home", "Work", null, "Work").forEach(panes::showList)

        assertEquals(emptyList(), panes.opened)
        assertFalse(panes.navigator.canNavigateBack(BackNavigationBehavior.PopLatest), "Back has to leave Notes")
    }

    @Test
    fun `with two panes a filter closes the note without leaving a trace of it`() = runTest {
        val panes = panes(NotesLayout.TWO_PANES)
        panes.openEditor(1)
        assertTrue(panes.isInEditor)

        panes.showList("Work")
        panes.showList("Home")

        assertEquals(emptyList(), panes.opened)
    }

    @Test
    fun `on a phone the list of a category goes back to the categories`() = runTest {
        val panes = panes(NotesLayout.SIDEBAR)

        panes.showList("Work")
        assertEquals(listOf<NotesDetailPaneContent?>(NotesList("Work")), panes.opened)

        panes.back()
        assertEquals(emptyList(), panes.opened)
    }

    // endregion
    // region The editor

    @Test
    fun `in the Sidebar style the editor goes back to its category`() = runTest {
        val panes = panes(NotesLayout.SIDEBAR)
        panes.showList("Work")
        panes.openEditor(1)
        assertEquals(ListDetailPaneScaffoldRole.Extra, panes.navigator.currentDestination?.pane)

        panes.closeEditor()

        assertEquals(listOf<NotesDetailPaneContent?>(NotesList("Work")), panes.opened)
    }

    @Test
    fun `a note that has been saved takes its pane with it`() = runTest {
        val panes = panes(NotesLayout.COMPACT)
        panes.openEditor(null)
        panes.onEditingChange(true)
        assertTrue(panes.isInEditor)

        panes.onEditingChange(false)

        assertFalse(panes.isInEditor)
    }

    @Test
    fun `leaving the editor does not go back twice when the ViewModel closes it later`() = runTest {
        val panes = panes(NotesLayout.SIDEBAR)
        panes.showList("Work")
        panes.openEditor(1)
        panes.onEditingChange(true)

        panes.closeEditor()
        panes.onEditingChange(false)

        assertEquals(listOf<NotesDetailPaneContent?>(NotesList("Work")), panes.opened)
    }

    @Test
    fun `turning the device while a note is being saved does not leave its pane empty`() = runTest {
        val panes = panes(NotesLayout.COMPACT, NoteDetail(1), isEditing = true)

        panes.onEditingChange(true)
        panes.onEditingChange(false)

        assertFalse(panes.isInEditor)
    }

    @Test
    fun `the editor that is about to open is not taken for one that has closed`() = runTest {
        val panes = panes(NotesLayout.COMPACT)
        panes.onEditingChange(false)
        panes.openEditor(1)

        panes.onEditingChange(false)

        assertTrue(panes.isInEditor)
    }

    // endregion
    // region After a process death

    @Test
    fun `the note that was open is opened again once`() = runTest {
        val panes = panes(NotesLayout.COMPACT, NoteDetail(2))
        assertNull(panes.noteToReopen(emptyList()), "without the notes it cannot be known")
        assertTrue(panes.isInEditor)

        assertEquals(notes[1], panes.noteToReopen(notes))
        assertNull(panes.noteToReopen(notes))
        assertTrue(panes.isInEditor)
    }

    @Test
    fun `a note that is not there any more leaves the list`() = runTest {
        val deleted = panes(NotesLayout.COMPACT, NoteDetail(9))
        assertNull(deleted.noteToReopen(notes))
        assertFalse(deleted.isInEditor)
    }

    @Test
    fun `nothing is opened again if the user is already somewhere else`() = runTest {
        val panes = panes(NotesLayout.TWO_PANES, NoteDetail(2))
        panes.showList("Work")

        assertNull(panes.noteToReopen(notes))
        assertEquals(emptyList(), panes.opened)
    }

    @Test
    fun `turning the device with the editor open does not open the note again`() = runTest {
        val panes = panes(NotesLayout.COMPACT, NoteDetail(2), isEditing = true)

        assertNull(panes.noteToReopen(notes))
        // Nor once it has been saved, in the same instant as the list changes.
        panes.onEditingChange(false)
        assertNull(panes.noteToReopen(notes))
        assertFalse(panes.isInEditor)
    }

    // endregion
    // region Turning

    @Test
    fun `the list of the phone does not stay as a destination in two panes`() = runTest {
        val panes = panes(NotesLayout.TWO_PANES, NotesList("Work"))

        panes.dropList()

        assertEquals(emptyList(), panes.opened)
    }

    @Test
    fun `a note opened with two panes goes back to the list after turning`() = runTest {
        val panes = panes(NotesLayout.TWO_PANES)
        panes.dropList()
        panes.showList("Work")
        panes.openEditor(1)

        panes.layout = NotesLayout.COMPACT
        panes.dropList()
        assertTrue(panes.isInEditor, "turning does not close the note")
        panes.closeEditor()

        assertEquals(emptyList(), panes.opened, "in Compact anything else is \"Select a note\" over the list")
    }

    @Test
    fun `two panes show the list beside the sidebar without a destination`() {
        val value = FakeNavigator(emptyList(), partitions = 2).scaffoldValue

        assertEquals(PaneAdaptedValue.Expanded, value[ListDetailPaneScaffoldRole.List])
        assertEquals(PaneAdaptedValue.Expanded, value[ListDetailPaneScaffoldRole.Detail])
    }

    @Test
    fun `the style only counts on a phone`() {
        assertEquals(NotesLayout.TWO_PANES, notesLayout(isExpanded = true, NotesListStyle.COMPACT))
        assertEquals(NotesLayout.TWO_PANES, notesLayout(isExpanded = true, NotesListStyle.SIDEBAR))
        assertEquals(NotesLayout.COMPACT, notesLayout(isExpanded = false, NotesListStyle.COMPACT))
        assertEquals(NotesLayout.SIDEBAR, notesLayout(isExpanded = false, NotesListStyle.SIDEBAR))
    }

    // endregion
}

/** The history of the real navigator, which is only made inside a composition: what is not needed here is missing. */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
private class FakeNavigator(
    opened: List<NotesDetailPaneContent>,
    private val partitions: Int = 1
) : ThreePaneScaffoldNavigator<NotesDetailPaneContent> {

    val history = mutableListOf(
        ThreePaneScaffoldDestinationItem<NotesDetailPaneContent>(ListDetailPaneScaffoldRole.List)
    ).apply {
        opened.forEach { add(ThreePaneScaffoldDestinationItem(ListDetailPaneScaffoldRole.Detail, it)) }
    }

    override val currentDestination get() = history.lastOrNull()

    override suspend fun navigateTo(pane: ThreePaneScaffoldRole, contentKey: NotesDetailPaneContent?) {
        history += ThreePaneScaffoldDestinationItem(pane, contentKey)
    }

    override fun canNavigateBack(backNavigationBehavior: BackNavigationBehavior): Boolean = history.size > 1

    /** Like the real one: without anywhere to go back to, it is left without any destination at all. */
    override suspend fun navigateBack(backNavigationBehavior: BackNavigationBehavior): Boolean {
        assertEquals(BackNavigationBehavior.PopLatest, backNavigationBehavior)
        val canGoBack = history.size > 1
        if (canGoBack) history.removeAt(history.lastIndex) else history.clear()
        return canGoBack
    }

    override val scaffoldValue: ThreePaneScaffoldValue
        get() = calculateThreePaneScaffoldValue(partitions, ListDetailPaneScaffoldDefaults.adaptStrategies(), history)

    override var isDestinationHistoryAware = true
    override val scaffoldDirective: PaneScaffoldDirective get() = error("Not needed")
    override val scaffoldState: ThreePaneScaffoldState get() = error("Not needed")
    override fun peekPreviousScaffoldValue(backNavigationBehavior: BackNavigationBehavior) = error("Not needed")
    override suspend fun seekBack(backNavigationBehavior: BackNavigationBehavior, fraction: Float) = error("Not needed")
}
