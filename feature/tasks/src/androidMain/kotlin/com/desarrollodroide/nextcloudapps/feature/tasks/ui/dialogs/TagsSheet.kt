package com.desarrollodroide.nextcloudapps.feature.tasks.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.tasks.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * @param known the ones other tasks have, to choose from without writing them.
 * @param onSave with the ones there were when it was opened, because there may be others by now.
 */
@Composable
internal fun TagsSheet(
    initial: List<String>,
    known: List<String>,
    onSave: (tags: List<String>, from: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val from by rememberSaveable { mutableStateOf(initial) }
    var tags by rememberSaveable { mutableStateOf(initial) }
    var text by rememberSaveable { mutableStateOf("") }
    fun withText() = (tags + text.trim()).filter { it.isNotEmpty() }.distinct()
    fun addText() { tags = withText(); text = "" }

    TasksSheet(onDismiss, title = stringResource(UiR.string.common_tags)) {
        if (tags.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (tag in tags) {
                    val description = stringResource(R.string.tasks_remove_tag, tag)
                    InputChip(
                        selected = true,
                        onClick = { tags = tags - tag },
                        label = { Text(tag) },
                        trailingIcon = { Icon(Icons.Filled.Close, contentDescription = null, Modifier.size(18.dp)) },
                        modifier = Modifier.semantics { contentDescription = description }
                    )
                }
            }
        }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(stringResource(R.string.tasks_new_tag)) },
            singleLine = true,
            trailingIcon = {
                IconButton(onClick = ::addText, enabled = text.isNotBlank()) {
                    Icon(Icons.Outlined.Add, contentDescription = stringResource(UiR.string.common_add))
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { addText() }),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().testTag("tasks_new_tag")
        )
        val others = known.filter { it !in tags && it.contains(text.trim(), ignoreCase = true) }.take(MAX_KNOWN)
        if (others.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (tag in others) {
                    SuggestionChip(onClick = { tags = tags + tag; text = "" }, label = { Text(tag) })
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) }
            // What is written counts, although it was not added one by one.
            Button(onClick = { onSave(withText(), from) }, modifier = Modifier.testTag("tasks_save_tags")) {
                Text(stringResource(UiR.string.common_save))
            }
        }
    }
}

private const val MAX_KNOWN = 20
