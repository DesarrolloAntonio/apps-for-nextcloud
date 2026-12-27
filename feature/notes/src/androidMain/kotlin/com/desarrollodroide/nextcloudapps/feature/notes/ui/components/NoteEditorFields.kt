package com.desarrollodroide.nextcloudapps.feature.notes.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.ui.components.MarkdownAction
import com.desarrollodroide.nextcloudapps.feature.ui.components.MarkdownToolbar
import com.desarrollodroide.nextcloudapps.feature.ui.components.TaskListMarkdown
import com.desarrollodroide.nextcloudapps.notes.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.markdownTypography

/**
 * In READING mode the title is drawn as a title, not as a form field with its outline.
 *
 * @param modified when it was last modified, in Unix seconds. With 0, as on a new note, nothing is drawn.
 */
@Composable
internal fun NoteHeading(title: String, modified: Long) {
    Text(
        text = title.ifBlank { stringResource(R.string.notes_untitled) },
        style = titleStyle,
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
}

/** The same letters for reading the title and for writing it. */
private val titleStyle = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold)

/** @param modifier goes on the field itself, inside its margins. */
@Composable
internal fun TitleField(title: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = title,
        onValueChange = onChange,
        placeholder = { Text(stringResource(R.string.notes_title), style = titleStyle) },
        textStyle = titleStyle,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .then(modifier),
        colors = editorFieldColors(),
        singleLine = true
    )
}

@Composable
private fun editorFieldColors() = with(MaterialTheme.colorScheme) {
    OutlinedTextFieldDefaults.colors(
        focusedBorderColor = outline.copy(alpha = 0.3f),
        unfocusedBorderColor = outline.copy(alpha = 0.1f),
        // With the Material color, a bold "Title" looks like an already written title. The same tone as the login.
        focusedPlaceholderColor = onSurfaceVariant.copy(alpha = 0.55f),
        unfocusedPlaceholderColor = onSurfaceVariant.copy(alpha = 0.55f)
    )
}

@Composable
internal fun CategoryChip(category: String, onClick: () -> Unit) {
    SuggestionChip(
        onClick = onClick,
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
}

/** @param onToggleTask null where the tasks cannot be ticked. It gets the whole text with the change in it. */
@Composable
internal fun NoteReader(content: String, onToggleTask: ((String) -> Unit)?) {
    // In Compose a `Text` cannot be selected, and so not copied, without a `SelectionContainer`.
    SelectionContainer {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            if (content.isNotEmpty()) {
                val typography = noteMarkdownTypography()
                TaskListMarkdown(
                    content = content,
                    modifier = Modifier.fillMaxWidth(),
                    onToggleTask = onToggleTask,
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
}

/**
 * The source of the note, with the buttons that write the Markdown. It takes the room that is left.
 *
 * @param onFormat a button has been pressed. It is not solved here with [content], which may already be behind what is
 *   being typed.
 */
@Composable
internal fun ColumnScope.NoteWriter(
    content: TextFieldValue,
    onChange: (TextFieldValue) -> Unit,
    onFormat: (MarkdownAction) -> Unit
) {
    MarkdownToolbar(onAction = onFormat, modifier = Modifier.padding(horizontal = 16.dp))
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedTextField(
        value = content,
        onValueChange = onChange,
        placeholder = { Text(stringResource(R.string.notes_write_your_note_supports_markdown)) },
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .padding(horizontal = 16.dp),
        colors = editorFieldColors(),
        maxLines = Int.MAX_VALUE
    )
    Spacer(modifier = Modifier.height(16.dp))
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
