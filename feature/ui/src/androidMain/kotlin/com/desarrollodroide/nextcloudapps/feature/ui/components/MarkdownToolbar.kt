package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.FormatStrikethrough
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.ui.R

/**
 * What each button of the markdown toolbar does.
 *
 * It is modeled as data instead of a `String` to concatenate because the insertion depends on the
 * cursor and the selection: it is not the same to wrap ("bold" on selected text) as to
 * mark the whole line ("list", "quote", "task").
 */
sealed interface MarkdownAction {
    /** Wraps the selection, or inserts [placeholder] already selected if nothing is chosen. */
    data class Wrap(val prefix: String, val suffix: String, val placeholder: String) : MarkdownAction

    /** Prepends [prefix] to the line where the cursor is (heading, list, quote, task). */
    data class LinePrefix(val prefix: String) : MarkdownAction
}

/**
 * Applies a toolbar action **at the cursor**: it wraps the selection and, if there is none, leaves the placeholder
 * selected so that typing replaces it, just as the iOS `MarkdownTextView` does.
 */
fun applyMarkdown(value: TextFieldValue, action: MarkdownAction): TextFieldValue {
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

/** The formatting buttons of the Markdown editors: a note and the description of a card. */
@Composable
fun MarkdownToolbar(
    onAction: (MarkdownAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val textPlaceholder = stringResource(R.string.ui_placeholder_text)
    val codePlaceholder = stringResource(R.string.ui_placeholder_code)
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
            contentDescription = stringResource(R.string.ui_bold),
            onClick = { onAction(MarkdownAction.Wrap("**", "**", textPlaceholder)) }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatItalic,
            contentDescription = stringResource(R.string.ui_italic),
            onClick = { onAction(MarkdownAction.Wrap("*", "*", textPlaceholder)) }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatStrikethrough,
            contentDescription = stringResource(R.string.ui_strikethrough),
            onClick = { onAction(MarkdownAction.Wrap("~~", "~~", textPlaceholder)) }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.Title,
            contentDescription = stringResource(R.string.ui_heading),
            onClick = { onAction(MarkdownAction.LinePrefix("# ")) }
        )
        MarkdownToolbarButton(
            icon = Icons.AutoMirrored.Outlined.FormatListBulleted,
            contentDescription = stringResource(R.string.ui_bullet_list),
            onClick = { onAction(MarkdownAction.LinePrefix("- ")) }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.FormatListNumbered,
            contentDescription = stringResource(R.string.ui_numbered_list),
            onClick = { onAction(MarkdownAction.LinePrefix("1. ")) }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.Code,
            contentDescription = stringResource(R.string.ui_code),
            onClick = { onAction(MarkdownAction.Wrap("`", "`", codePlaceholder)) }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.Link,
            contentDescription = stringResource(R.string.ui_link),
            onClick = { onAction(MarkdownAction.Wrap("[", "](url)", textPlaceholder)) }
        )
        MarkdownToolbarButton(
            icon = Icons.Outlined.CheckBox,
            contentDescription = stringResource(R.string.ui_checkbox),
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
