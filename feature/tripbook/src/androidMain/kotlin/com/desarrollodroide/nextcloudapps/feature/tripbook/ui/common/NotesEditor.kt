package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.ui.components.DiscardChangesDialog
import com.desarrollodroide.nextcloudapps.feature.ui.components.MarkdownSection
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookLimits
import com.desarrollodroide.nextcloudapps.tripbook.R
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/**
 * The notes of a place or of a trip while they are being written: what there was when they were opened, and what there is
 * now. Every way out goes through [leave], so that nothing is lost without asking.
 */
@Stable
class NotesEditor internal constructor(draft: String?, private var before: String) {
    /** Null while they are only read. */
    var draft by mutableStateOf(draft)
        private set
    private var waiting by mutableStateOf<(() -> Unit)?>(null)

    val isAsking: Boolean get() = waiting != null

    fun open(text: String) {
        before = text
        draft = text
    }

    fun write(text: String) {
        draft = text
    }

    /** [onChange] gets the text and the one it started from. One that is going to be refused stays here. */
    fun save(onChange: (text: String, before: String) -> Unit) {
        val text = draft ?: return
        if (text != before) onChange(text, before)
        if (text.length <= TripbookLimits.TEXT) draft = null
    }

    /** Does [action] now, or once the user says that what they have written can be lost. */
    fun leave(action: () -> Unit = {}) {
        if (draft != null && draft != before) {
            waiting = action
        } else {
            draft = null
            action()
        }
    }

    fun keepEditing() {
        waiting = null
    }

    fun discard() {
        val action = waiting
        waiting = null
        draft = null
        action?.invoke()
    }

    companion object {
        internal val Saver: Saver<NotesEditor, Any> = listSaver(
            save = { listOf(it.draft, it.before) },
            restore = { NotesEditor(it[0], it[1].orEmpty()) }
        )
    }
}

/** It goes with the screen and not with [NotesSection], which can be scrolled out of it. */
@Composable
fun rememberNotesEditor(ownerId: String): NotesEditor =
    rememberSaveable(ownerId, saver = NotesEditor.Saver) { NotesEditor(null, "") }

/** What asks before leaving [editor] behind. Once in each screen, after its other `BackHandler`s: the last one wins. */
@Composable
fun NotesEditorGuard(editor: NotesEditor) {
    BackHandler(enabled = editor.draft != null) { editor.leave() }
    if (editor.isAsking) DiscardChangesDialog(onKeepEditing = editor::keepEditing, onDiscard = editor::discard)
}

@Composable
fun NotesSection(
    editor: NotesEditor,
    notes: String,
    placeholder: String,
    emptyText: String,
    inputTestTag: String,
    onChange: (text: String, before: String) -> Unit,
    modifier: Modifier = Modifier,
    /** What the notes are of has been deleted elsewhere: there is nowhere to save them. */
    isGone: Boolean = false,
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (isGone) DeletedWhileWriting()
    MarkdownSection(
        title = stringResource(R.string.tripbook_notes),
        content = notes,
        draft = editor.draft,
        onDraftChange = editor::write,
        onEdit = { editor.open(notes) },
        onSave = { if (!isGone) editor.save(onChange) },
        onCancel = { editor.leave() },
        placeholder = placeholder,
        emptyText = emptyText,
        onToggleTask = { onChange(it, notes) },
        inputTestTag = inputTestTag
    )
}

@Composable
internal fun DeletedWhileWriting() = Text(
    stringResource(R.string.tripbook_deleted_while_writing),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.error,
    modifier = Modifier.testTag("tb_deleted_while_writing")
)

/** Says how long a text is once it is longer than what the server takes. */
internal fun tooLong(text: String, max: Int): (@Composable () -> Unit)? =
    if (text.length <= max) null else { { Text(stringResource(R.string.tripbook_too_long, text.length, max)) } }

/**
 * What is open. If it is deleted elsewhere while the user is writing in it, it goes on being the last that there was: the
 * screen would go away with the text.
 */
@Composable
internal fun <T : Any> keptWhile(isWriting: Boolean, id: String?, current: T?): T? {
    var last by remember(id) { mutableStateOf(current) }
    if (current != null && current != last) last = current
    return current ?: last.takeIf { isWriting }
}

/** For what is written in a form: it is still there after a rotation, and if the system closes the app. */
internal fun <T : Any> jsonSaver(serializer: KSerializer<T>): Saver<T, String> = Saver(
    save = { Json.encodeToString(serializer, it) },
    restore = { Json.decodeFromString(serializer, it) }
)
