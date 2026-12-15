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
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components.TagChip
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags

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
    var tagsText by rememberSaveable { mutableStateOf(bookmark.tags.joinToString(", ")) }
    // Nothing was validated here. The use case requires a scheme (`^(https?|ftp|file)://`), so typing
    // "example.com" (which the create dialog accepts and completes by itself) closed the dialog,
    // lost what was typed and replaced the LIST with a full-screen error.
    var urlError by rememberSaveable { mutableStateOf(false) }
    
    AlertDialog(
        // A `Dialog` opens its own composition root, so MainActivity's `testTagsAsResourceId`
        // does not reach it: without this, the test tags inside are invisible to UiAutomator even
        // though they are on screen.
        // `imePadding`: with the keyboard open the Add/Cancel buttons ended up BEHIND the keyboard and the
        // dialog only scrolled as far as "Save to". On a 411 dp phone there was no way to finish creating
        // the bookmark: Enter does not close the keyboard and Back closes the whole dialog, losing what
        // was typed.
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
        title = { Text("Edit Bookmark") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // Height cap: without it the column grows and pushes the buttons off screen as soon as the
                    // keyboard appears.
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
                        { Text("Enter a valid address, like example.com") }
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
                    label = { Text("Title") },
                    placeholder = { Text("Bookmark title") },
                    modifier = Modifier.fillMaxWidth().testTag("bm_dlg_edit_bookmark_title"),
                    singleLine = true
                )
                
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    placeholder = { Text("Optional description") },
                    modifier = Modifier.fillMaxWidth().testTag("bm_dlg_edit_bookmark_description"),
                    minLines = 2,
                    maxLines = 3
                )
                
                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    label = { Text("Tags") },
                    placeholder = { Text("Separate with commas") },
                    supportingText = { Text("e.g., work, important, reading") },
                    modifier = Modifier.fillMaxWidth().testTag("bm_dlg_edit_bookmark_tags"),
                    singleLine = true
                )
                
                // Show tag chips
                if (tagsText.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        tagsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { tag ->
                            TagChip(tag)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    // Same criterion as when creating: a missing scheme is completed and, if it is still
                    // not valid, the dialog stays open with what was typed and the error on the field.
                    val normalized = normalizeUrl(url)
                    if (normalized == null) {
                        urlError = true
                    } else {
                        val tags = tagsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                        onSave(title, normalized, description, tags)
                    }
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("bm_dlg_edit_bookmark_cancel")) {
                Text("Cancel")
            }
        }
    )
}


/**
 * The URL as it has to be sent, or `null` if it is not valid.
 *
 * `ManageBookmarksUseCase` requires a scheme, so "example.com" is completed to "https://example.com"
 * (as the create dialog does) instead of bouncing off the use case.
 */
internal fun normalizeUrl(url: String): String? {
    val cleaned = url.trim()
    if (cleaned.isBlank()) return null
    // A URL has no spaces. "qa example" came out as "https://qa example", the server answered 400
    // and the change stayed pending forever.
    if (cleaned.any { it.isWhitespace() }) return null
    val withScheme = when {
        cleaned.startsWith("http://") || cleaned.startsWith("https://") -> cleaned
        // A different scheme (ftp://, file://) is respected: the use case accepts them.
        Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(cleaned) -> cleaned
        else -> "https://$cleaned"
    }
    // After the scheme there must be something that looks like a host.
    val rest = withScheme.substringAfter("://")
    return if (rest.isNotBlank() && !rest.startsWith("/")) withScheme else null
}
