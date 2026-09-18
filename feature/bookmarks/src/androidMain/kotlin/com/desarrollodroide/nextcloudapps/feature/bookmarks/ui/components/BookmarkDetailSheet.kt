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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.dialogs.normalizarUrl
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.ExperimentalTime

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
    var tagsText by rememberSaveable(bookmark.id) { mutableStateOf(bookmark.tags.joinToString(", ")) }
    var urlError by rememberSaveable(bookmark.id) { mutableStateOf(false) }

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
                    text = "Bookmark Details",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Row {
                    IconButton(onClick = { isEditing = !isEditing }) {
                        Icon(
                            imageVector = if (isEditing) Icons.Default.Close else Icons.Default.Edit,
                            contentDescription = if (isEditing) "Cancel edit" else "Edit"
                        )
                    }
                    IconButton(onClick = onOpenUrl) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "Open in browser"
                        )
                    }
                }
            }

            if (isEditing) {
                // Editable fields
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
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
                        { Text("Enter a valid address, like example.com") }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Notes") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 6
                )

                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    label = { Text("Tags (comma separated)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                // Tag suggestions
                if (availableTags.isNotEmpty()) {
                    val currentTags = tagsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                    val suggestions = availableTags.filter { it !in currentTags }.take(8)
                    if (suggestions.isNotEmpty()) {
                        Text(
                            text = "Available tags:",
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
                        // QA17-05-03: el mismo criterio que el diálogo de editar (QA-A3-06). Sin él, lo
                        // escrito llegaba tal cual al caso de uso, que lo rechazaba: la hoja salía del
                        // modo edición perdiéndolo y la lista de detrás se cambiaba por un error.
                        val normalizada = normalizarUrl(url)
                        if (normalizada == null) {
                            urlError = true
                        } else {
                            val tags = tagsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                            onSave(title, description, tags, normalizada)
                            isEditing = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save Changes")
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
                            EtiquetaChip(tag)
                        }
                    }
                }

                HorizontalDivider()

                // Info section
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailInfoRow("Click count", "${bookmark.clickcount}")
                    DetailInfoRow("Added", formatTimestamp(bookmark.added))
                    bookmark.lastmodified?.let {
                        DetailInfoRow("Last modified", formatTimestamp(it))
                    }
                    if (!bookmark.available) {
                        DetailInfoRow("Status", "Unavailable", isError = true)
                    }
                    if (bookmark.archivedFile != null) {
                        DetailInfoRow("Archived", "Yes")
                    }
                    if (bookmark.folders.isNotEmpty()) {
                        val folderNames = bookmark.folders.mapNotNull { folderId ->
                            allFolders.findFolderById(folderId)?.title
                        }.ifEmpty { listOf("${bookmark.folders.size} folder(s)") }
                        DetailInfoRow("In folders", folderNames.joinToString(", "))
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
                    Text("Delete Bookmark")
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

@OptIn(ExperimentalTime::class)
private fun formatTimestamp(timestamp: Long): String {
    return try {
        // Nextcloud Bookmarks returns `added` / `lastmodified` as Unix seconds.
        // Use kotlinx-datetime for a calendar-correct conversion (the previous manual
        // math assumed 30-day months and 365-day years, producing impossible dates
        // like "2026-02-30" and drifting further over time).
        val localDateTime = Instant.fromEpochSeconds(timestamp)
            .toLocalDateTime(TimeZone.currentSystemDefault())

        val year = localDateTime.year
        val month = localDateTime.monthNumber.toString().padStart(2, '0')
        val day = localDateTime.dayOfMonth.toString().padStart(2, '0')
        val hour = localDateTime.hour.toString().padStart(2, '0')
        val minute = localDateTime.minute.toString().padStart(2, '0')

        "$year-$month-$day $hour:$minute"
    } catch (e: Exception) {
        "Unknown"
    }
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
