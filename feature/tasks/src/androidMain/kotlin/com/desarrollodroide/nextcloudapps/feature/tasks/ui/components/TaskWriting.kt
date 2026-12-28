package com.desarrollodroide.nextcloudapps.feature.tasks.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.desarrollodroide.nextcloudapps.feature.ui.components.MarkdownToolbar
import com.desarrollodroide.nextcloudapps.feature.ui.components.TaskListMarkdown
import com.desarrollodroide.nextcloudapps.feature.ui.components.applyMarkdown
import com.desarrollodroide.nextcloudapps.tasks.R
import kotlinx.coroutines.delay
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** Leaves [save] done when what is being written goes out of the screen, whichever way it goes. */
@Composable
private fun SaveOnLeaving(save: () -> Unit) {
    val latest by rememberUpdatedState(save)
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { latest() }
    DisposableEffect(Unit) { onDispose { latest() } }
}

/** The title of an open task, which is written on itself. An empty one goes back to what it was. */
@Composable
internal fun TaskTitleField(title: String, onRename: (title: String, from: String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(title) }
    // What it said when it started to be written.
    var from by rememberSaveable { mutableStateOf(title) }
    var isFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    // While it is being written, what comes from outside waits.
    LaunchedEffect(title) {
        if (!isFocused || text == from) {
            text = title
            from = title
        }
    }
    fun save() {
        if (text.isBlank()) {
            text = title
        } else if (text.trim() != from) {
            onRename(text, from)
            from = text.trim()
        }
    }
    SaveOnLeaving(::save)
    val label = stringResource(R.string.tasks_title_hint)
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        value = text,
        // It has no lines: the key for a new one is the one to finish.
        onValueChange = { if ('\n' in it) focusManager.clearFocus() else text = it },
        textStyle = MaterialTheme.typography.headlineMedium
            .copy(fontWeight = FontWeight.Bold, color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        modifier = Modifier.fillMaxWidth().testTag("task_title").semantics { contentDescription = label }
            .onFocusChanged {
                if (isFocused && !it.isFocused) save()
                isFocused = it.isFocused
            }
    )
}

/** The notes of an open task: read with their format, and written in Markdown as everywhere else in the app. */
@Composable
internal fun TaskNotes(notes: String, canChange: Boolean, onNotes: (notes: String, from: String) -> Unit) {
    if (notes.isBlank() && !canChange) return
    var isWriting by rememberSaveable { mutableStateOf(false) }
    SectionHeader(
        text = stringResource(UiR.string.common_notes),
        aside = null,
        isFirst = false,
        action = if (!canChange) null else ({
            IconButton(onClick = { isWriting = !isWriting }, modifier = Modifier.testTag("task_edit_notes")) {
                Icon(
                    imageVector = if (isWriting) Icons.Filled.Check else Icons.Outlined.Edit,
                    contentDescription = stringResource(
                        if (isWriting) R.string.tasks_notes_finish else UiR.string.common_edit
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        })
    )
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        when {
            isWriting && canChange -> NotesField(notes, onNotes)
            notes.isBlank() -> Text(
                text = stringResource(R.string.tasks_notes_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable { isWriting = true }.padding(18.dp)
            )
            else -> SelectionContainer {
                // With the last box that was ticked, until it comes back from the device: the next one goes on top.
                var shown by remember(notes) { mutableStateOf(notes) }
                TaskListMarkdown(
                    content = shown,
                    modifier = Modifier.padding(18.dp),
                    onToggleTask = if (!canChange) null else ({ ticked ->
                        onNotes(ticked, shown)
                        shown = ticked
                    })
                )
            }
        }
    }
}

@Composable
private fun NotesField(notes: String, onNotes: (notes: String, from: String) -> Unit) {
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(notes, TextRange(notes.length)))
    }
    // The last text of here, to tell its echo from what somebody else has written.
    var saved by rememberSaveable { mutableStateOf(notes) }
    LaunchedEffect(notes) {
        if (notes != saved.trimEnd() && field.text == saved) field = TextFieldValue(notes, TextRange(notes.length))
        if (field.text == notes) saved = notes
    }
    fun save() {
        if (field.text != saved) {
            val from = saved
            saved = field.text
            onNotes(field.text, from)
        }
    }
    SaveOnLeaving(::save)
    LaunchedEffect(field.text) {
        delay(SAVE_AFTER_MS)
        save()
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val colors = MaterialTheme.colorScheme
    val label = stringResource(UiR.string.common_notes)
    Column(Modifier.padding(12.dp)) {
        MarkdownToolbar(onAction = { field = applyMarkdown(field, it) })
        BasicTextField(
            value = field,
            onValueChange = { field = it },
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp).padding(6.dp).focusRequester(focus)
                .testTag("task_notes").semantics { contentDescription = label }
        )
    }
}

/** How long after the last key: each time is a change that goes to the server. */
private const val SAVE_AFTER_MS = 1_500L
