package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.joinTags
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.normalizeUrl
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.parseTags
import com.desarrollodroide.nextcloudapps.feature.ui.components.TagChip
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BookmarkDetailSheet(
    bookmark: Bookmark,
    availableTags: List<String>,
    allFolders: List<Folder> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (title: String, description: String, tags: List<String>, url: String) -> Unit,
    onOpenUrl: () -> Unit,
    onDelete: () -> Unit
) {
    var isEditing by rememberSaveable(bookmark.id) { mutableStateOf(false) }
    var title by rememberSaveable(bookmark.id) { mutableStateOf(bookmark.title) }
    var description by rememberSaveable(bookmark.id) { mutableStateOf(bookmark.description) }
    var url by rememberSaveable(bookmark.id) { mutableStateOf(bookmark.url) }
    var tagsText by rememberSaveable(bookmark.id) { mutableStateOf(joinTags(bookmark.tags)) }
    var urlError by rememberSaveable(bookmark.id) { mutableStateOf(false) }
    val knownTags = bookmark.tags + availableTags

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header with edit toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.bookmarks_bookmark_details),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Row {
                    IconButton(onClick = { isEditing = !isEditing }) {
                        Icon(
                            imageVector = if (isEditing) Icons.Default.Close else Icons.Default.Edit,
                            contentDescription = stringResource(
                                if (isEditing) R.string.bookmarks_cancel_edit else UiR.string.common_edit
                            )
                        )
                    }
                    IconButton(onClick = onOpenUrl) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = stringResource(UiR.string.common_open_in_browser)
                        )
                    }
                }
            }

            if (isEditing) {
                // Editable fields
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.bookmarks_title)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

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
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.bookmarks_notes)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 6
                )

                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    label = { Text(stringResource(R.string.bookmarks_tags_comma_separated)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                // Tag suggestions
                if (availableTags.isNotEmpty()) {
                    val currentTags = parseTags(tagsText, knownTags).toSet()
                    val suggestions = availableTags.filter { it !in currentTags }.take(8)
                    if (suggestions.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.bookmarks_available_tags),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            suggestions.forEach { tag ->
                                AssistChip(
                                    onClick = {
                                        tagsText = if (tagsText.isBlank()) tag
                                        else "$tagsText, $tag"
                                    },
                                    label = {
                                        Text(
                                            text = "+ $tag",
                                            fontSize = 12.sp
                                        )
                                    },
                                    modifier = Modifier.height(28.dp),
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                                    ),
                                    border = null
                                )
                            }
                        }
                    }
                }

                // Save button
                Button(
                    onClick = {
                        // Same criterion as the edit dialog: if the URL is not valid, the sheet stays in edit mode with
                        // what was typed and the error on the field.
                        val normalized = normalizeUrl(url)
                        if (normalized == null) {
                            urlError = true
                        } else {
                            val tags = parseTags(tagsText, knownTags)
                            onSave(title, description, tags, normalized)
                            isEditing = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.bookmarks_save_changes))
                }
            } else {
                // Read-only view
                // Title
                Text(
                    text = bookmark.title.ifEmpty { bookmark.url },
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium
                )

                // URL
                Text(
                    text = bookmark.url,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.primary
                )

                // Description
                if (bookmark.description.isNotEmpty()) {
                    Text(
                        text = bookmark.description,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                    )
                }

                // Tags
                if (bookmark.tags.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        bookmark.tags.forEach { tag ->
                            TagChip(tag)
                        }
                    }
                }

                HorizontalDivider()

                // Info section
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailInfoRow(stringResource(R.string.bookmarks_click_count), "${bookmark.clickcount}")
                    DetailInfoRow(stringResource(R.string.bookmarks_added), formatTimestamp(bookmark.added))
                    bookmark.lastmodified?.let {
                        DetailInfoRow(stringResource(R.string.bookmarks_last_modified), formatTimestamp(it))
                    }
                    if (!bookmark.available) {
                        DetailInfoRow(
                            stringResource(R.string.bookmarks_status),
                            stringResource(R.string.bookmarks_unavailable),
                            isError = true
                        )
                    }
                    if (bookmark.archivedFile != null) {
                        DetailInfoRow(
                            stringResource(R.string.bookmarks_archived_mark), stringResource(R.string.bookmarks_yes)
                        )
                    }
                    if (bookmark.folders.isNotEmpty()) {
                        val folderNames = bookmark.folders.mapNotNull { folderId ->
                            allFolders.findFolderById(folderId)?.title
                        }.ifEmpty {
                            val count = bookmark.folders.size
                            listOf(pluralStringResource(R.plurals.bookmarks_folder_count, count, count))
                        }
                        DetailInfoRow(stringResource(R.string.bookmarks_in_folders), folderNames.joinToString(", "))
                    }
                }

                // Delete button
                OutlinedButton(
                    onClick = onDelete,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.bookmarks_delete_bookmark))
                }
            }
        }
    }
}

@Composable
private fun DetailInfoRow(
    label: String,
    value: String,
    isError: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
        Text(
            text = value,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = if (isError) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurface
        )
    }
}

/** Epoch seconds as "2026-02-05 14:30", in the device's time zone. */
@OptIn(ExperimentalTime::class)
private fun formatTimestamp(timestamp: Long): String {
    val local = Instant.fromEpochSeconds(timestamp).toLocalDateTime(TimeZone.currentSystemDefault())
    fun Int.twoDigits() = toString().padStart(2, '0')
    return "${local.date} ${local.hour.twoDigits()}:${local.minute.twoDigits()}"
}

/**
 * Recursively searches for a folder by ID in a hierarchical folder list.
 */
private fun List<Folder>.findFolderById(id: Int): Folder? {
    for (folder in this) {
        if (folder.id == id) return folder
        folder.children?.findFolderById(id)?.let { return it }
    }
    return null
}
