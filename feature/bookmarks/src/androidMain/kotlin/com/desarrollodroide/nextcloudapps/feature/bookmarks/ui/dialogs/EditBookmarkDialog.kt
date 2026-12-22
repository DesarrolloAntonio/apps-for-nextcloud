package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.TagChip
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.joinTags
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.normalizeUrl
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.parseTags
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import com.desarrollodroide.nextcloudapps.ui.R as UiR

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditBookmarkDialog(
    bookmark: Bookmark,
    onDismiss: () -> Unit,
    onSave: (title: String, url: String, description: String, tags: List<String>) -> Unit
) {
    var title by rememberSaveable { mutableStateOf(bookmark.title) }
    var url by rememberSaveable { mutableStateOf(bookmark.url) }
    var description by rememberSaveable { mutableStateOf(bookmark.description) }
    var tagsText by rememberSaveable { mutableStateOf(joinTags(bookmark.tags)) }
    var urlError by rememberSaveable { mutableStateOf(false) }
    
    AlertDialog(
        // A `Dialog` opens its own composition root, so MainActivity's `testTagsAsResourceId` does not reach it:
        // without `exposeTestTags`, UiAutomator does not see the test tags inside.
        //
        // `imePadding`: without it the buttons are hidden BEHIND the keyboard, and Back closes the whole
        // dialog, losing what was typed.
        modifier = Modifier
            .exposeTestTags()
            .imePadding(),
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(stringResource(R.string.bookmarks_edit_bookmark)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // Height cap: without it the column grows and pushes the buttons off screen when the keyboard
                    // appears.
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // URL (editable)
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        urlError = false
                    },
                    label = { Text("URL") },
                    isError = urlError,
                    supportingText = if (urlError) {
                        { Text(stringResource(R.string.bookmarks_enter_a_valid_address_like_example_com)) }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth().testTag("bm_dlg_edit_bookmark_url"),
                    enabled = true,
                    singleLine = true
                )
                
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.bookmarks_title)) },
                    placeholder = { Text(stringResource(R.string.bookmarks_bookmark_title)) },
                    modifier = Modifier.fillMaxWidth().testTag("bm_dlg_edit_bookmark_title"),
                    singleLine = true
                )
                
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(UiR.string.common_description)) },
                    placeholder = { Text(stringResource(R.string.bookmarks_optional_description)) },
                    modifier = Modifier.fillMaxWidth().testTag("bm_dlg_edit_bookmark_description"),
                    minLines = 2,
                    maxLines = 3
                )
                
                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    label = { Text(stringResource(UiR.string.common_tags)) },
                    placeholder = { Text(stringResource(R.string.bookmarks_separate_with_commas)) },
                    supportingText = { Text(stringResource(R.string.bookmarks_e_g_work_important_reading)) },
                    modifier = Modifier.fillMaxWidth().testTag("bm_dlg_edit_bookmark_tags"),
                    singleLine = true
                )
                
                // Show tag chips
                if (tagsText.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        parseTags(tagsText, known = bookmark.tags).forEach { tag ->
                            TagChip(tag)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    // Validated here because the use case rejects a URL without a scheme, and by then the dialog has
                    // closed and what was typed is lost.
                    val normalized = normalizeUrl(url)
                    if (normalized == null) {
                        urlError = true
                    } else {
                        val tags = parseTags(tagsText, known = bookmark.tags)
                        onSave(title, normalized, description, tags)
                    }
                }
            ) {
                Text(stringResource(UiR.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("bm_dlg_edit_bookmark_cancel")) {
                Text(stringResource(UiR.string.common_cancel))
            }
        }
    )
}
