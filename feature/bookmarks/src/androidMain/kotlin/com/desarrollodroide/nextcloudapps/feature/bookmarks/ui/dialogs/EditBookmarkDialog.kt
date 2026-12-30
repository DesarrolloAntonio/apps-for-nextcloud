package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.PreviewBookmarks
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.joinTags
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.normalizeUrl
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.parseTags
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.ui.R as UiR

@Composable
internal fun EditBookmarkDialog(
    bookmark: Bookmark,
    onDismiss: () -> Unit,
    onSave: (title: String, url: String, description: String, tags: List<String>) -> Unit
) {
    var title by rememberSaveable { mutableStateOf(bookmark.title) }
    var url by rememberSaveable { mutableStateOf(bookmark.url) }
    var description by rememberSaveable { mutableStateOf(bookmark.description) }
    var tagsText by rememberSaveable { mutableStateOf(joinTags(bookmark.tags)) }
    var urlError by rememberSaveable { mutableStateOf(false) }

    val onConfirm = {
        // Validated here because the use case rejects a URL without a scheme, and by then the dialog has
        // closed and what was typed is lost.
        val normalized = normalizeUrl(url)
        if (normalized == null) {
            urlError = true
        } else {
            onSave(title, normalized, description, parseTags(tagsText, known = bookmark.tags))
        }
    }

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
            BookmarkForm {
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        urlError = false
                    },
                    label = { Text(stringResource(R.string.bookmarks_url_label)) },
                    isError = urlError,
                    supportingText = if (urlError) {
                        { Text(stringResource(R.string.bookmarks_enter_a_valid_address_like_example_com)) }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth().testTag("bm_dlg_edit_bookmark_url"),
                    singleLine = true
                )
                BookmarkTitleField(title, { title = it }, testTag = "bm_dlg_edit_bookmark_title")
                BookmarkDescriptionField(
                    value = description,
                    onValueChange = { description = it },
                    testTag = "bm_dlg_edit_bookmark_description"
                )
                BookmarkTagsField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    known = bookmark.tags,
                    testTag = "bm_dlg_edit_bookmark_tags"
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(UiR.string.common_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("bm_dlg_edit_bookmark_cancel")) {
                Text(stringResource(UiR.string.common_cancel))
            }
        }
    )
}

@ThemePreviews
@Composable
private fun EditBookmarkDialogPreview() {
    AppTheme { EditBookmarkDialog(PreviewBookmarks.full, onDismiss = {}, onSave = { _, _, _, _ -> }) }
}
