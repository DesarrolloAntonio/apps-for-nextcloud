package com.desarrollodroide.nextcloudapps.feature.notes.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NotesUiState
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.editedNote
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.isDraftBlank
import com.desarrollodroide.nextcloudapps.feature.ui.components.FocusSink
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.components.applyMarkdown
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.notes.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlinx.coroutines.delay

/** What can be done with the note that is open. */
data class NoteEditorActions(
    val onTitleChange: (String) -> Unit,
    val onContentChange: (String) -> Unit,
    val onCategoryClick: () -> Unit,
    val onToggleFavorite: (Note) -> Unit,
    val onDelete: (Note) -> Unit,
    val onSave: () -> Unit,
    /**
     * Leaving the editor. It **saves**, it does not discard: there is no "cancel", as in Apple Notes or on the web.
     *
     * The autosave waits for a pause in the typing, so discarding here would lose the last thing typed, or a whole
     * new note.
     */
    val onClose: () -> Unit,
)

/** The note that is open, to read it or to write it. */
@Composable
fun NoteEditor(
    state: NotesUiState,
    actions: NoteEditorActions,
    modifier: Modifier = Modifier
) {
    val isNewNote = state.editingNoteId == null
    // The note is shared with you **without write permission**: the server rejects the `PUT`, so editing is not
    // offered.
    val isReadOnly = state.editedNote?.readonly == true

    // An EXISTING note opens for reading, not to show its source: that is what iOS does
    // (`NoteEditorView.viewerContent`) and the web. A new note opens in edit mode, obviously.
    //
    // The value of the FIRST composition is frozen on purpose: `isNewNote` becomes false as soon as the autosave
    // creates the note, and the editor would jump to reading mode in the middle of typing. Saved, so that rotating
    // the phone does not do it either.
    val startedAsNewNote = rememberSaveable { isNewNote }
    var isReading by rememberSaveable { mutableStateOf(!startedAsNewNote) }
    if (isReadOnly && !isReading) isReading = true

    // The body is edited as a `TextFieldValue` and not as a `String` because the markdown toolbar needs to know
    // **where the cursor is**.
    var contentField by remember { mutableStateOf(TextFieldValue(state.editContent)) }
    // While typing the field wins and the content of the state is only its echo, which arrives late: taking it back
    // would lose and reorder characters. It is taken only when somebody else has changed the text.
    LaunchedEffect(state.editorTextVersion) {
        val content = state.editContent
        if (content != contentField.text) {
            val caret = contentField.selection.start.coerceIn(0, content.length)
            contentField = TextFieldValue(content, TextRange(caret))
        }
    }
    fun setContent(newValue: TextFieldValue) {
        val textChanged = newValue.text != contentField.text
        contentField = newValue
        if (textChanged) actions.onContentChange(newValue.text)
    }

    val titleFocusRequester = remember { FocusRequester() }
    val entry = newNoteEntry(isNewNote, titleFocusRequester)

    // Not an `AppPane`: this bar has no name or blur, and the text keeps away from a navigation bar at the side.
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { NoteEditorBar(state, actions, isReading, isReadOnly, onReadingChange = { isReading = it }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .graphicsLayer {
                    // The entry of a new note. It respects the system ANIMATOR_DURATION_SCALE: with animations disabled
                    // it is instant, and the cursor remains the only cue.
                    alpha = entry.value
                    translationY = (1f - entry.value) * 24.dp.toPx()
                }
        ) {
            // The Title field is the first focusable of the pane, so just opening a note would focus it and open the
            // keyboard. The sink takes that focus.
            //
            // But ONLY on an existing note. On a new one the keyboard is exactly what is wanted, and the sink would
            // eat the focus requested by `titleFocusRequester`.
            if (!startedAsNewNote) FocusSink()
            if (isReading) {
                NoteHeading(state.editTitle, modified = state.editedNote?.modified ?: 0L)
            } else {
                TitleField(state.editTitle, actions.onTitleChange, Modifier.focusRequester(titleFocusRequester))
            }
            Spacer(modifier = Modifier.height(8.dp))
            CategoryChip(state.editCategory, actions.onCategoryClick)
            Spacer(modifier = Modifier.height(12.dp))
            if (isReading) {
                NoteReader(
                    content = state.editContent,
                    // The `- [ ]` checkboxes can be ticked, like on the web: it edits the content and the autosave
                    // uploads it.
                    onToggleTask = if (isReadOnly) null else { text -> setContent(contentField.copy(text = text)) }
                )
            } else {
                NoteWriter(
                    content = contentField,
                    onChange = { setContent(it) },
                    onFormat = { action -> setContent(applyMarkdown(contentField, action)) }
                )
            }
        }
    }
}

/**
 * The "+" that creates a note is far from where the editor opens on a tablet, and the change goes unnoticed. That is
 * why there are two cues: the cursor in the title, right where you are going to type, and the animated entry. Color is
 * not one of them, because it cannot be the only channel (WCAG 1.4.1), and out of the corner of the eye the one of a
 * small label is not noticeable: movement is.
 *
 * @return how far the entry has got, from 0 to 1. On a note that already exists it is 1 from the start.
 */
@Composable
private fun newNoteEntry(
    isNewNote: Boolean,
    titleFocusRequester: FocusRequester
): Animatable<Float, AnimationVector1D> {
    val entry = remember { Animatable(1f) }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(isNewNote) {
        if (isNewNote) {
            // A single `requestFocus()` is NOT enough on a phone: the editor pane enters animated and on the first
            // frame the field is not attached yet, so the request has to be repeated.
            var gotFocus = false
            repeat(20) {
                if (!gotFocus) {
                    gotFocus = titleFocusRequester.requestFocus()
                    if (!gotFocus) delay(25)
                }
            }
            if (gotFocus) keyboard?.show()
            entry.snapTo(0f)
            entry.animateTo(1f, animationSpec = tween(durationMillis = 260))
        } else {
            // If `isNewNote` becomes false in the middle of the animation, the coroutine is cancelled wherever it is
            // and `entry` stays there: near 0 the whole panel would be invisible (`alpha = entry.value`), even though
            // its buttons respond.
            entry.snapTo(1f)
        }
    }
    return entry
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteEditorBar(
    state: NotesUiState,
    actions: NoteEditorActions,
    isReading: Boolean,
    isReadOnly: Boolean,
    onReadingChange: (Boolean) -> Unit
) {
    val note = state.editedNote
    TopAppBar(
        title = {
            // Only a new note has a label, which makes it noticeable that something was just created. For an existing
            // one it would be redundant: its title is right below, and the category is in its chip.
            if (state.editingNoteId == null) Text(stringResource(R.string.notes_new_note_title_case))
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent
        ),
        navigationIcon = {
            // The editor is always pushed, also on a tablet, so there is always somewhere to go back to.
            TopBarButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(UiR.string.common_back),
                onClick = actions.onClose
            )
        },
        actions = {
            if (isReadOnly) ReadOnlyChip() else ReadingButton(isReading, onReadingChange)
            if (note != null) FavoriteButton(note.favorite, onClick = { actions.onToggleFavorite(note) })
            // Without write permission the note cannot be deleted either: the server answers
            // 403 and the note would stay hidden in `PENDING_DELETE` forever.
            if (note != null && !isReadOnly) {
                TopBarButton(
                    icon = Icons.Default.Delete,
                    contentDescription = stringResource(R.string.notes_delete_note),
                    onClick = { actions.onDelete(note) },
                    contentColor = MaterialTheme.colorScheme.error
                )
            }
            // In reading mode there is nothing to save: back already saves and closes.
            if (!isReadOnly && !isReading) {
                TopBarButton(
                    icon = Icons.Default.Check,
                    contentDescription = stringResource(R.string.notes_save_note),
                    onClick = actions.onSave,
                    enabled = !state.isDraftBlank
                )
            }
        }
    )
}

/** In place of the pencil, it says why it is not there. */
@Composable
private fun ReadOnlyChip() {
    AssistChip(
        onClick = { },
        enabled = false,
        label = { Text(stringResource(R.string.notes_read_only)) },
        leadingIcon = {
            Icon(imageVector = Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
        }
    )
}

@Composable
private fun ReadingButton(isReading: Boolean, onReadingChange: (Boolean) -> Unit) {
    TopBarButton(
        icon = if (isReading) Icons.Default.Edit else Icons.Default.Visibility,
        contentDescription = stringResource(if (isReading) UiR.string.common_edit else UiR.string.common_preview),
        onClick = { onReadingChange(!isReading) }
    )
}

@Composable
private fun FavoriteButton(isFavorite: Boolean, onClick: () -> Unit) {
    TopBarButton(
        icon = if (isFavorite) Icons.Default.Star else Icons.Outlined.StarBorder,
        contentDescription = stringResource(
            if (isFavorite) R.string.notes_remove_from_favorites else R.string.notes_add_to_favorites
        ),
        onClick = onClick,
        contentColor = if (isFavorite) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant
    )
}

// region Previews

@Composable
private fun EditorPreview(state: NotesUiState) {
    AppTheme { NoteEditor(state, NoteEditorActions({}, {}, {}, {}, {}, {}, {})) }
}

private val openedNote = Note(
    id = 1,
    title = "Monday meeting",
    content = "# Points\n\n- [x] Review the backlog\n- [ ] Close the release\n",
    category = "Work",
    favorite = true,
    modified = 1_756_000_000L
)

private fun reading(note: Note) = NotesUiState(
    allNotes = listOf(note),
    isEditing = true,
    editingNoteId = note.id,
    editTitle = note.title,
    editContent = note.content,
    editCategory = note.category
)

/** The ✓ has to come out OFF: without title or body there is nothing to save. */
@ThemePreviews
@Composable
private fun NewNotePreview() = EditorPreview(NotesUiState(isEditing = true))

@ThemePreviews
@Composable
private fun ExistingNotePreview() = EditorPreview(reading(openedNote))

@ThemePreviews
@Composable
private fun ReadOnlyNotePreview() = EditorPreview(reading(openedNote.copy(readonly = true)))

@ThemePreviews
@Composable
private fun EmptyNotePreview() = EditorPreview(reading(openedNote.copy(content = "")))

// endregion
