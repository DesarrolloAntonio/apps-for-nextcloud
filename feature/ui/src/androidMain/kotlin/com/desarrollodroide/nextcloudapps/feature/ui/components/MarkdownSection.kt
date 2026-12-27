package com.desarrollodroide.nextcloudapps.feature.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.ui.R

/**
 * A panel with a Markdown text that is read rendered and edited in place, with the formatting toolbar on top.
 *
 * @param title it heads the panel, and it is also the name of the field for TalkBack.
 * @param draft what is being typed, or null if it is not being edited.
 * @param placeholder what the field says while the draft is empty.
 * @param emptyText what is shown in reading mode when there is no [content].
 * @param readOnly no edit button, and the task checkboxes cannot be ticked.
 * @param onToggleTask a task was ticked: the whole text with its new state. It arrives without going through [onSave],
 *   because it is a one-tap gesture and not a text edit. Null, the checkboxes cannot be ticked.
 */
@Composable
fun MarkdownSection(
    title: String,
    content: String,
    draft: String?,
    onDraftChange: (String) -> Unit,
    onEdit: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    placeholder: String,
    emptyText: String,
    modifier: Modifier = Modifier,
    readOnly: Boolean = false,
    onToggleTask: ((String) -> Unit)? = null,
    inputTestTag: String? = null
) {
    // The header goes INSIDE the panel. Outside, it would separate the title from the block it titles.
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }

                if (!readOnly) {
                    Row {
                        if (draft != null) {
                            IconButton(onClick = onCancel, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.common_cancel),
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        IconButton(
                            onClick = if (draft != null) onSave else onEdit,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = if (draft != null) Icons.Outlined.Check else Icons.Outlined.Edit,
                                contentDescription = stringResource(
                                    if (draft != null) R.string.common_save else R.string.common_edit
                                ),
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (draft != null && !readOnly) {
                // Not a `String`: the toolbar writes where the cursor is.
                var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
                    mutableStateOf(TextFieldValue(draft))
                }
                val setField: (TextFieldValue) -> Unit = {
                    field = it
                    onDraftChange(it.text)
                }
                MarkdownToolbar(onAction = { setField(applyMarkdown(field, it)) })

                Spacer(modifier = Modifier.height(8.dp))

                // Without this, "Edit" opens the field without focus or keyboard, and you have to tap it again.
                val inputFocus = remember { FocusRequester() }
                LaunchedEffect(Unit) { inputFocus.requestFocus() }

                // Edit mode - simple TextField without border
                BasicTextField(
                    value = field,
                    onValueChange = setField,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(inputFocus)
                        // Own tag and name: the hint text of the `decorationBox` does not reach the accessibility
                        // tree, and a test looking for "the first EditText" would type into another field.
                        .optionalTestTag(inputTestTag)
                        .semantics { contentDescription = title }
                        .heightIn(min = 150.dp)
                        .background(
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(12.dp),
                    textStyle = TextStyle(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp
                    ),
                    decorationBox = { innerTextField ->
                        Box {
                            if (draft.isEmpty()) {
                                Text(
                                    text = placeholder,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    fontSize = 14.sp
                                )
                            }
                            innerTextField()
                        }
                    }
                )
            } else {
                // View mode - rendered Markdown, with clickable task checkboxes.
                if (content.isNotEmpty()) {
                    TaskListMarkdown(
                        content = content,
                        modifier = Modifier.fillMaxWidth(),
                        onToggleTask = if (readOnly) null else onToggleTask
                    )
                } else {
                    Text(
                        text = emptyText,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}
