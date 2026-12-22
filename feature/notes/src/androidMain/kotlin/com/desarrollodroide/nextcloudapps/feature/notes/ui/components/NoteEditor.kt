package com.desarrollodroide.nextcloudapps.feature.notes.ui.components

import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.feature.ui.components.applyMarkdown
import com.desarrollodroide.nextcloudapps.feature.ui.components.MarkdownToolbar
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AssistChip
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.ui.components.FocusSink
import com.desarrollodroide.nextcloudapps.notes.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import com.mikepenz.markdown.m3.Markdown
import com.desarrollodroide.nextcloudapps.feature.ui.components.TaskListMarkdown
import com.mikepenz.markdown.m3.markdownTypography
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditor(
    title: String,
    content: String,
    category: String,
    /** When it was last modified, in Unix seconds. With `0`, as on a new note, nothing is drawn. */
    modified: Long = 0,
    isFavorite: Boolean = false,
    isNewNote: Boolean = false,
    /**
     * The note is shared with you **without write permission**: the server rejects the `PUT`, so editing is not
     * offered.
     */
    readOnly: Boolean = false,
    onTitleChange: (String) -> Unit,
    onContentChange: (String) -> Unit,
    /** Another one when the text changes from outside, and not because of [onContentChange]. */
    textVersion: Int = 0,
    onCategoryClick: () -> Unit,
    onSave: () -> Unit,
    /**
     * Leaving the editor. It **saves**, it does not discard: there is no "cancel", as in Apple Notes or on the web.
     *
     * The autosave waits for a pause in the typing, so discarding here would lose the last thing typed, or a whole
     * new note.
     */
    onClose: () -> Unit,
    onToggleFavorite: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    // An EXISTING note opens for reading, not to show its source: that is what iOS does
    // (`NoteEditorView.viewerContent`) and the web. A new note opens in edit mode, obviously.
    //
    // The value of the FIRST composition is frozen on purpose: `isNewNote` becomes false as soon as the autosave
    // creates the note, and the editor would jump to reading mode in the middle of typing. Saved, so that rotating
    // the phone does not do it either.
    val startedAsNewNote = rememberSaveable { isNewNote }
    var isPreviewMode by rememberSaveable { mutableStateOf(!startedAsNewNote) }
    if (readOnly && !isPreviewMode) isPreviewMode = true

    // The body is edited as a `TextFieldValue` and not as a `String` because the markdown toolbar needs to know
    // **where the cursor is**.
    var contentField by remember { mutableStateOf(TextFieldValue(content)) }
    // While typing the field wins and [content] is only its echo, which arrives late: taking it back would lose and
    // reorder characters. It is taken only when somebody else has changed the text.
    LaunchedEffect(textVersion) {
        if (content != contentField.text) {
            val caret = contentField.selection.start.coerceIn(0, content.length)
            contentField = TextFieldValue(content, TextRange(caret))
        }
    }
    fun setContent(newValue: TextFieldValue) {
        val textChanged = newValue.text != contentField.text
        contentField = newValue
        if (textChanged) onContentChange(newValue.text)
    }

    // The "+" that creates a note is far from where the editor opens on a tablet, and the change goes unnoticed. That
    // is why there are two cues: the cursor in the title, right where you are going to type, and the animated entry
    // below. Color is not one of them, because it cannot be the only channel (WCAG 1.4.1).
    val titleFocusRequester = remember { FocusRequester() }
    // Movement and not an accent tint: out of the corner of the eye, the color of a small label is not noticeable.
    val enter = remember { Animatable(1f) }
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
            enter.snapTo(0f)
            enter.animateTo(1f, animationSpec = tween(durationMillis = 260))
        } else {
            // If `isNewNote` becomes false in the middle of the animation, the coroutine is cancelled wherever it is
            // and `enter` stays there: near 0 the whole panel would be invisible (`alpha = enter.value`), even though
            // its buttons respond.
            enter.snapTo(1f)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        // Only a new note has a label, which makes it noticeable that something was just created. For
                        // an existing one it would be redundant: its title is right below, and the category is in its
                        // chip.
                        if (isNewNote) Text(stringResource(R.string.notes_new_note_title_case))
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = androidx.compose.ui.graphics.Color.Transparent,
                        scrolledContainerColor = androidx.compose.ui.graphics.Color.Transparent
                    ),
                    navigationIcon = {
                        FilledIconButton(
                            onClick = onClose,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(UiR.string.common_back)
                            )
                        }
                    },
                    actions = {
                        if (readOnly) {
                            // Instead of the pencil, say why it is not there.
                            AssistChip(
                                onClick = { },
                                enabled = false,
                                label = { Text(stringResource(R.string.notes_read_only)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        } else {
                            FilledIconButton(
                                onClick = { isPreviewMode = !isPreviewMode },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = if (isPreviewMode) Icons.Default.Edit
                                    else Icons.Default.Visibility,
                                    contentDescription = stringResource(
                                        if (isPreviewMode) UiR.string.common_edit else UiR.string.common_preview
                                    )
                                )
                            }
                        }
                        if (onToggleFavorite != null) {
                            FilledIconButton(
                                onClick = onToggleFavorite,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = if (isFavorite) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = if (isFavorite) Icons.Default.Star
                                    else Icons.Outlined.StarBorder,
                                    contentDescription = if (isFavorite) stringResource(
                                        R.string.notes_remove_from_favorites
                                    )
                                    else stringResource(R.string.notes_add_to_favorites)
                                )
                            }
                        }
                        // Without write permission the note cannot be deleted either: the server answers
                        // 403 and the note would stay hidden in `PENDING_DELETE` forever.
                        if (onDelete != null && !readOnly) {
                            FilledIconButton(
                                onClick = onDelete,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.error
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.notes_delete_note)
                                )
                            }
                        }
                        // In reading mode there is nothing to save: back already saves and closes.
                        if (!readOnly && !isPreviewMode) FilledIconButton(
                            onClick = onSave,
                            // Nextcloud Notes derives the title from the first line, so a note with only a body can
                            // be saved. It is only blocked when there is NOTHING to save, which the server rejects
                            // ("Note must have a title or content").
                            enabled = title.isNotBlank() || content.isNotBlank(),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = stringResource(R.string.notes_save_note)
                            )
                        }
                    }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .graphicsLayer {
                    // The entry of a new note (see `enter`). It respects the system ANIMATOR_DURATION_SCALE: with
                    // animations disabled it is instant, and the cursor remains the only cue.
                    alpha = enter.value
                    translationY = (1f - enter.value) * 24.dp.toPx()
                }
        ) {
            // The Title field is the first focusable of the pane, so just opening a note would focus it and open the
            // keyboard. The sink takes that focus.
            //
            // But ONLY on an existing note. On a new one the keyboard is exactly what is wanted, and the sink would
            // eat the focus requested by `titleFocusRequester`.
            if (!startedAsNewNote) FocusSink()
            // In READING mode the title is drawn as a title, not as a form field with its outline.
            if (isPreviewMode) {
                Text(
                    text = title.ifBlank { stringResource(R.string.notes_untitled) },
                    style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
                )
                // It is on opening a note when one wonders whether it is from this week or from a year ago.
                val modifiedDate = formatNoteDate(modified)
                if (modifiedDate.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.notes_modified, modifiedDate),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                    )
                }
            } else {
            // Title field
            OutlinedTextField(
                value = title,
                onValueChange = onTitleChange,
                placeholder = {
                    Text(
                        stringResource(R.string.notes_title),
                        style = TextStyle(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                },
                textStyle = TextStyle(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .focusRequester(titleFocusRequester),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
                    // With the Material color, a bold "Title" looks like an already written title. The same tone as
                    // the login.
                    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                ),
                singleLine = true
            )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Category chip
            SuggestionChip(
                onClick = onCategoryClick,
                label = {
                    Text(
                        text = category.ifBlank { stringResource(UiR.string.common_no_category) },
                        style = MaterialTheme.typography.labelMedium
                    )
                },
                icon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Label,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (isPreviewMode) {
                // Preview mode - rendered Markdown. In Compose a `Text` cannot be selected, and so not copied,
                // without a `SelectionContainer`.
                SelectionContainer {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                ) {
                    if (content.isNotEmpty()) {
                        // The `- [ ]` checkboxes can be ticked, like on the web: it edits the content and the
                        // autosave uploads it.
                        val typography = noteMarkdownTypography()
                        TaskListMarkdown(
                            content = content,
                            modifier = Modifier.fillMaxWidth(),
                            onToggleTask = if (readOnly) null else { text -> setContent(contentField.copy(text = text)) },
                            renderMarkdown = { c, m -> Markdown(content = c, typography = typography, modifier = m) }
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.notes_this_note_is_empty),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
                }
            } else {
                // Edit mode - Markdown toolbar + text editor
                MarkdownToolbar(
                    onAction = { action -> setContent(applyMarkdown(contentField, action)) },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Content editor
                OutlinedTextField(
                    value = contentField,
                    onValueChange = { setContent(it) },
                    placeholder = {
                        Text(stringResource(R.string.notes_write_your_note_supports_markdown))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
                        focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    ),
                    maxLines = Int.MAX_VALUE
                )

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
    } // Surface
}

@Preview
@Composable
fun NoteEditorNewEmptyPreview() {
    MaterialTheme {
        // The ✓ has to come out OFF: without title or body there is nothing to save, and the
        // server rejects the note ("Note must have a title or content").
        NoteEditor(
            title = "",
            content = "",
            category = "",
            isNewNote = true,
            onTitleChange = {},
            onContentChange = {},
            onCategoryClick = {},
            onSave = {},
            onClose = {}
        )
    }
}

@Preview
@Composable
fun NoteEditorExistingPreview() {
    MaterialTheme {
        NoteEditor(
            title = "Monday meeting",
            content = "# Points\n\n- Review the backlog\n- Close the release\n",
            category = "Work",
            isFavorite = true,
            isNewNote = false,
            onTitleChange = {},
            onContentChange = {},
            onCategoryClick = {},
            onSave = {},
            onClose = {},
            onToggleFavorite = {},
            onDelete = {}
        )
    }
}

/**
 * Sizes of the headings of a note in reading mode.
 *
 * By default the library gives `h1`–`h3` the Material *display* styles (57, 45 and 36 sp), meant for screen
 * headlines: a `# Title` would eat half the phone screen. Here they go from 24 to 16 sp, with the body at 16 sp, and
 * in bold so that they can be told apart from it.
 */
@Composable
private fun noteMarkdownTypography() = with(MaterialTheme.typography) {
    markdownTypography(
        h1 = headlineSmall.copy(fontWeight = FontWeight.Bold),
        h2 = titleLarge.copy(fontWeight = FontWeight.Bold),
        h3 = titleLarge.copy(fontSize = 19.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
        h4 = titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
        h5 = titleMedium.copy(fontWeight = FontWeight.SemiBold),
        h6 = titleMedium.copy(fontWeight = FontWeight.Medium)
    )
}
