package com.desarrollodroide.nextcloudapps.feature.notes.ui.components

import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AssistChip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.ui.components.FocusSink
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
    /**
     * When it was last touched, in Unix seconds. `0` on a new note, which has never been
     * modified, in which case nothing is drawn.
     */
    modified: Long = 0,
    isFavorite: Boolean = false,
    isNewNote: Boolean = false,
    /**
     * The note is shared with you **without write permission**. Editing it is not offered: the
     * server rejects the `PUT` and that used to end in a phantom conflict.
     */
    readOnly: Boolean = false,
    onTitleChange: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onCategoryClick: () -> Unit,
    onSave: () -> Unit,
    /**
     * Leaving the editor. It **saves**, it does not discard.
     *
     * This used to be called `onCancel` and the back arrow called `cancelEditing()`. With the
     * 2 s autosave that was not "cancelling" but a partial delete: what was typed in the last
     * two seconds was lost, and a NEW note written in under two seconds **vanished entirely**,
     * with no warning (on a tablet the note existed neither in Room nor on the server).
     * It was also inconsistent with Android itself: the system back gesture is captured by the
     * scaffold and did NOT go through here, so the gesture kept and the arrow deleted.
     *
     * iOS already left by saving. Now both platforms do the same, which is also what
     * Apple Notes and the Nextcloud web do: there is no "cancel", there is undo.
     */
    onClose: () -> Unit,
    onToggleFavorite: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    /** Hide the back arrow when the editor is a permanently-visible pane
     *  (tablet 3-pane), where there is nothing to navigate back from. */
    showBackButton: Boolean = true
) {
    // An EXISTING note opens for reading, not to show its source: that is what iOS does
    // (`NoteEditorView.viewerContent`) and the web. A new note opens in edit mode, obviously.
    //
    // `remember { isNewNote }` freezes the value of the FIRST composition on purpose: `isNewNote`
    // becomes false as soon as the autosave creates the note, and without freezing it the editor
    // would jump to reading mode in the middle of typing.
    val startedAsNewNote = remember { isNewNote }
    var isPreviewMode by remember { mutableStateOf(!startedAsNewNote) }
    if (readOnly && !isPreviewMode) isPreviewMode = true

    // The body is edited as a `TextFieldValue` and not as a `String` because the markdown toolbar
    // needs to know **where the cursor is**: it used to do `onContentChange(content + markdown)`, so
    // editing in the middle of a note and pressing "bold" sent the `**text**` to the end of the
    // document. iOS already did it right (that is why its `MarkdownTextView` is a `UITextView`).
    var contentField by remember { mutableStateOf(TextFieldValue(content)) }
    var isTyping by remember { mutableStateOf(false) }
    // Realigned when the text changes from OUTSIDE (switching notes, restoring after the process
    // was killed, resolving a conflict) **and only while nobody is typing**.
    //
    // The ViewModel state arrives late (one asynchronous update per key),
    // so in a burst this effect fired with an OLD value and reset the field with it:
    // characters were lost and reordered. Seen on the emulator: "RAPIDO0123456789" ended up
    // as "RAPDO034679…1I". With focus the field wins, which is what the Compose guide says
    // for asynchronously hoisted state; without focus whoever brings the text from outside wins.
    LaunchedEffect(content, isTyping) {
        if (!isTyping && content != contentField.text) {
            val caret = contentField.selection.start.coerceIn(0, content.length)
            contentField = TextFieldValue(content, TextRange(caret))
        }
    }
    fun setContent(newValue: TextFieldValue) {
        val textChanged = newValue.text != contentField.text
        contentField = newValue
        if (textChanged) onContentChange(newValue.text)
    }

    // The "+" that creates the note is in ANOTHER pane. On a tablet the change happens far from where you
    // tapped, and "Edit Note" → "New Note" are two almost identical texts: it goes unnoticed. Two
    // cues, and on purpose not only color (WCAG 1.4.1: color cannot be the only channel).
    val titleFocusRequester = remember { FocusRequester() }
    // The cursor in the Title: movement, and right where you are going to type.
    // An accent tint on the "New Note" label was also tried and **was not noticeable**: color
    // needs SURFACE, and there it is ~150 px of text seen out of the corner of the eye. Replaced by the
    // animated entry below: peripheral vision detects movement, not color nuances.
    val enter = remember { Animatable(1f) }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(isNewNote) {
        if (isNewNote) {
            // A single `requestFocus()` is NOT enough on the phone: the editor pane enters animated and
            // on the first frame the field is not attached yet, so the request fires,
            // the `runCatching` swallowed it and you were left with a new note without cursor or keyboard
            // (seen: `dumpsys input_method` → `mInputShown=false`). On the tablet it worked by luck
            // because both panes are already composed. It retries until it grabs.
            var gotFocus = false
            repeat(20) {
                if (!gotFocus) {
                    gotFocus = runCatching { titleFocusRequester.requestFocus() }.isSuccess
                    if (!gotFocus) delay(25)
                }
            }
            if (gotFocus) keyboard?.show()
            enter.snapTo(0f)
            enter.animateTo(1f, animationSpec = tween(durationMillis = 260))
        } else {
            // This branch is NOT decorative: without it the editor stays BLANK.
            // `isNewNote` can become false in the middle of the animation (you change category on the
            // tablet: `selectCategory` leaves `selectedNote = null` for an instant (isNewNote true, the
            // animation starts at alpha 0) and right after the first note gets selected).
            // When the key changes, the coroutine is CANCELLED wherever it is, and `enter` stays frozen
            // near 0: the whole panel, which uses `alpha = enter.value`, is invisible even though
            // its buttons respond. Reset the alpha when leaving "new note" mode.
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
                        // "Edit Note" was a MODE label, not a content label, and it also
                        // lied by omission: every open note is editable, so it distinguished
                        // nothing. The note title is right below in a huge TextField, and the
                        // category in its chip, so repeating either of them here is redundant.
                        // It is left empty for an existing note (like Keep or Apple Notes), and so
                        // "New Note" goes from being one of two almost equal labels to the ONLY one that
                        // appears: that is what makes it noticeable that you just created something.
                        if (isNewNote) Text("New Note")
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = androidx.compose.ui.graphics.Color.Transparent,
                        scrolledContainerColor = androidx.compose.ui.graphics.Color.Transparent
                    ),
                    navigationIcon = {
                        if (showBackButton) {
                            FilledIconButton(
                                onClick = onClose,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    // It was "Cancel", and it also lied: with the autosave it did not
                                    // cancel anything, it only threw away the last 2 s.
                                    contentDescription = "Back"
                                )
                            }
                        }
                    },
                    actions = {
                        if (readOnly) {
                            // Instead of the pencil, say why it is not there.
                            AssistChip(
                                onClick = { },
                                enabled = false,
                                label = { Text("Read-only") },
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
                                    contentDescription = if (isPreviewMode) "Edit" else "Preview"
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
                                    contentDescription = if (isFavorite) "Remove from favorites"
                                    else "Add to favorites"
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
                                    contentDescription = "Delete note"
                                )
                            }
                        }
                        // In reading mode the ✓ had nothing to save; back already
                        // saves and closes. It is only shown while editing.
                        if (!readOnly && !isPreviewMode) FilledIconButton(
                            onClick = onSave,
                            // Nextcloud Notes derives the title from the first line, so requiring
                            // a separate title would block saving a note with only a body. It is only
                            // blocked when there is NOTHING to save, which is also what the
                            // server rejects ("Note must have a title or content"). Parity with
                            // iOS, which already disabled it (NoteEditorView).
                            enabled = title.isNotBlank() || content.isNotBlank(),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Save note"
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
                    // Content entry when creating a note. The "+" lives in ANOTHER pane, so
                    // without this the change happens outside where you are looking and you do not notice.
                    // It respects the system ANIMATOR_DURATION_SCALE: with animations disabled
                    // it is instant and the cursor remains the only cue, which is correct.
                    alpha = enter.value
                    translationY = (1f - enter.value) * 24.dp.toPx()
                }
        ) {
            // The Title field is the first focusable of the pane, so the automatic capture picked it
            // and opened the keyboard just by opening a note. The sink takes it.
            //
            // But ONLY when opening an existing note. On a new note the keyboard is exactly what
            // is wanted, and the sink ate the focus requested by `titleFocusRequester`: on the phone you
            // created a note and were left without cursor and keyboard (`mInputShown=false`).
            // The old comment said it "does not get in the way of the new note"; it did.
            if (!startedAsNewNote) FocusSink()
            // In READING mode the title is drawn as a title, not as a form field with
            // its outline: that outline was left over from when the editor had no reading mode.
            if (isPreviewMode) {
                Text(
                    text = title.ifBlank { "Untitled" },
                    style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
                )
                // The date was in the list and was lost right when opening the note, which is when
                // one wonders whether what is being read is from this week or from a year ago. It goes here, as
                // in the design (*11 — Note*).
                val modifiedAgo = formatRelativeTime(modified)
                if (modifiedAgo.isNotBlank()) {
                    Text(
                        text = "Modified $modifiedAgo",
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
                        "Title",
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
                    // With the Material color, a bold "Title" looked like an already written title.
                    // The same tone as the login.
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
                        text = category.ifBlank { "No category" },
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
                // Preview mode - rendered Markdown.
                // SelectionContainer: in Compose a `Text` cannot be selected unless one
                // wraps it. Without this, the note in reading mode could not even be copied.
                SelectionContainer {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                ) {
                    if (content.isNotEmpty()) {
                        // The `- [ ]` checkboxes were just a drawing; the Notes web marks them
                        // with a tap. Ticking edits the content and the autosave uploads it.
                        val typography = noteMarkdownTypography()
                        TaskListMarkdown(
                            content = content,
                            modifier = Modifier.fillMaxWidth(),
                            onToggleTask = if (readOnly) null else onContentChange,
                            renderMarkdown = { c, m -> Markdown(content = c, typography = typography, modifier = m) }
                        )
                    } else {
                        Text(
                            // "Nothing to preview" sounded like a broken preview mode;
                            // what is happening is that the note is empty.
                            text = "This note is empty",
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
                        Text("Write your note (supports Markdown)...")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 16.dp)
                        // With focus the field wins: see the comment on `isTyping`.
                        .onFocusChanged { isTyping = it.isFocused },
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

/**
 * What each button of the markdown toolbar does.
 *
 * It is modeled as data instead of a `String` to concatenate because the insertion depends on the
 * cursor and the selection: it is not the same to wrap ("bold" on selected text) as to
 * mark the whole line ("list", "quote", "task").
 */
internal sealed interface MarkdownAction {
    /** Wraps the selection, or inserts [placeholder] already selected if nothing is chosen. */
    data class Wrap(val prefix: String, val suffix: String, val placeholder: String) : MarkdownAction

    /** Prepends [prefix] to the line where the cursor is (heading, list, quote, task). */
    data class LinePrefix(val prefix: String) : MarkdownAction
}

/**
 * Applies a toolbar action **at the cursor**.
 *
 * This used to be `onContentChange(content + markdown)`: editing in the middle of a note, pressing
 * "bold" wrote `**text**` at the END of the document. Now it wraps the selection and, if there is no
 * selection, leaves the placeholder text selected so you replace it by typing, just as
 * the iOS `MarkdownTextView` does.
 */
internal fun applyMarkdown(value: TextFieldValue, action: MarkdownAction): TextFieldValue {
    val source = value.text
    return when (action) {
        is MarkdownAction.Wrap -> {
            val start = value.selection.min
            val end = value.selection.max
            val selected = source.substring(start, end)
            val body = selected.ifEmpty { action.placeholder }
            val result = source.substring(0, start) + action.prefix + body + action.suffix +
                source.substring(end)
            val bodyStart = start + action.prefix.length
            TextFieldValue(result, TextRange(bodyStart, bodyStart + body.length))
        }
        is MarkdownAction.LinePrefix -> {
            val cursor = value.selection.min
            // Start of the cursor's line. `lastIndexOf` looks backwards from `cursor - 1`
            // so that when already at the start of a line it does not jump to the previous one.
            val lineStart = if (cursor == 0) 0 else source.lastIndexOf('\n', cursor - 1) + 1
            val result = source.substring(0, lineStart) + action.prefix + source.substring(lineStart)
            TextFieldValue(result, TextRange(cursor + action.prefix.length))
        }
    }
}

@Composable
private fun MarkdownToolbar(
    onAction: (MarkdownAction) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(8.dp)
            )
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatBold,
            contentDescription = "Bold",
            onClick = { onAction(MarkdownAction.Wrap("**", "**", "text")) }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatItalic,
            contentDescription = "Italic",
            onClick = { onAction(MarkdownAction.Wrap("*", "*", "text")) }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatStrikethrough,
            contentDescription = "Strikethrough",
            onClick = { onAction(MarkdownAction.Wrap("~~", "~~", "text")) }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.Title,
            contentDescription = "Heading",
            onClick = { onAction(MarkdownAction.LinePrefix("# ")) }
        )
        MarkdownToolbarButton(
            icon = Icons.AutoMirrored.Outlined.FormatListBulleted,
            contentDescription = "Bullet list",
            onClick = { onAction(MarkdownAction.LinePrefix("- ")) }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatListNumbered,
            contentDescription = "Numbered list",
            onClick = { onAction(MarkdownAction.LinePrefix("1. ")) }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.Code,
            contentDescription = "Code",
            onClick = { onAction(MarkdownAction.Wrap("`", "`", "code")) }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.Link,
            contentDescription = "Link",
            onClick = { onAction(MarkdownAction.Wrap("[", "](url)", "text")) }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.CheckBox,
            contentDescription = "Checkbox",
            onClick = { onAction(MarkdownAction.LinePrefix("- [ ] ")) }
        )
    }
}

@Composable
private fun MarkdownToolbarButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(36.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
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
 * The library sets `h1`–`h3` by default to the Material *display* styles (57, 45 and 36 sp):
 * meant for screen headlines, not for the text of a note, where a `# Title` ate
 * half the phone screen. Here they go from 24 to 16 sp,
 * a little bigger than the body at most (16 sp), in bold so they can still be told apart.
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
