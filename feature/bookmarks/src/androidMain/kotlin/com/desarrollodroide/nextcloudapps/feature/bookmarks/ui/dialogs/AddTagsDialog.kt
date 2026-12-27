package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.parseTags
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** Asks for the tags to add to the bookmarks that are ticked. */
@Composable
internal fun AddTagsDialog(
    availableTags: List<String>,
    onDismiss: () -> Unit,
    onApply: (List<String>) -> Unit
) {
    var tagsText by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        // Without `imePadding` the buttons are hidden UNDER the keyboard.
        modifier = Modifier.imePadding(),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bookmarks_add_tags_title_case)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    label = { Text(stringResource(R.string.bookmarks_tags_comma_separated)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                if (availableTags.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.bookmarks_suggestions),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(availableTags.take(10)) { tag ->
                            AssistChip(
                                onClick = { tagsText = if (tagsText.isBlank()) tag else "$tagsText, $tag" },
                                label = { Text(tag, fontSize = 12.sp) },
                                modifier = Modifier.height(28.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val tags = parseTags(tagsText, known = availableTags)
                    if (tags.isNotEmpty()) onApply(tags)
                },
                enabled = tagsText.isNotBlank()
            ) { Text(stringResource(UiR.string.common_apply)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) }
        }
    )
}

@ThemePreviews
@Composable
private fun AddTagsDialogPreview() {
    AppTheme { AddTagsDialog(listOf("admin", "cli", "nextcloud"), onDismiss = {}, onApply = {}) }
}
