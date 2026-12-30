package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel.find
import com.desarrollodroide.nextcloudapps.feature.ui.components.TagChip
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import java.io.Serializable
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** All that is known about a bookmark. The pencil turns it into a form. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookmarkDetailSheet(
    bookmark: Bookmark,
    availableTags: List<String>,
    allFolders: List<Folder>,
    onDismiss: () -> Unit,
    onSave: (title: String, description: String, tags: List<String>, url: String) -> Unit,
    onOpenUrl: () -> Unit,
    onDelete: () -> Unit
) {
    var isEditing by rememberSaveable(bookmark.id) { mutableStateOf(false) }
    // Here and not in the form: leaving the edition and coming back finds what was typed.
    var draft by rememberSaveable(bookmark.id) { mutableStateOf(BookmarkDraft(bookmark)) }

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
            SheetHeader(isEditing, onEditToggle = { isEditing = !isEditing }, onOpenUrl)
            if (isEditing) {
                EditForm(
                    draft = draft,
                    onDraftChange = { draft = it },
                    knownTags = bookmark.tags + availableTags,
                    availableTags = availableTags,
                    onSave = { title, description, tags, url ->
                        onSave(title, description, tags, url)
                        isEditing = false
                    }
                )
            } else {
                Details(bookmark, allFolders)
                DeleteButton(onDelete)
            }
        }
    }
}

@Composable
private fun SheetHeader(isEditing: Boolean, onEditToggle: () -> Unit, onOpenUrl: () -> Unit) {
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
            IconButton(onClick = onEditToggle) {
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
}

// region Editing

/** What is being written, as it is in the fields. */
private data class BookmarkDraft(
    val title: String,
    val url: String,
    val description: String,
    val tags: String,
    val hasUrlError: Boolean = false
) : Serializable {
    constructor(bookmark: Bookmark) :
        this(bookmark.title, bookmark.url, bookmark.description, joinTags(bookmark.tags))
}

/** @param knownTags see [parseTags]. */
@Composable
private fun EditForm(
    draft: BookmarkDraft,
    onDraftChange: (BookmarkDraft) -> Unit,
    knownTags: List<String>,
    availableTags: List<String>,
    onSave: (title: String, description: String, tags: List<String>, url: String) -> Unit
) {
    OutlinedTextField(
        value = draft.title,
        onValueChange = { onDraftChange(draft.copy(title = it)) },
        label = { Text(stringResource(R.string.bookmarks_title)) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
    )
    OutlinedTextField(
        value = draft.url,
        onValueChange = { onDraftChange(draft.copy(url = it, hasUrlError = false)) },
        label = { Text(stringResource(R.string.bookmarks_url_label)) },
        isError = draft.hasUrlError,
        supportingText = if (draft.hasUrlError) {
            { Text(stringResource(R.string.bookmarks_enter_a_valid_address_like_example_com)) }
        } else {
            null
        },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
    )
    OutlinedTextField(
        value = draft.description,
        onValueChange = { onDraftChange(draft.copy(description = it)) },
        label = { Text(stringResource(R.string.bookmarks_notes)) },
        modifier = Modifier.fillMaxWidth(),
        minLines = 3,
        maxLines = 6
    )
    OutlinedTextField(
        value = draft.tags,
        onValueChange = { onDraftChange(draft.copy(tags = it)) },
        label = { Text(stringResource(R.string.bookmarks_tags_comma_separated)) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
    )
    val tags = parseTags(draft.tags, knownTags)
    TagSuggestions(
        tags = availableTags.filter { it !in tags }.take(8),
        onTagClick = { tag ->
            onDraftChange(draft.copy(tags = if (draft.tags.isBlank()) tag else "${draft.tags}, $tag"))
        }
    )
    Button(
        onClick = {
            // Same criterion as the edit dialog: if the URL is not valid, the sheet stays in edit mode with
            // what was typed and the error on the field.
            val url = normalizeUrl(draft.url)
            if (url == null) {
                onDraftChange(draft.copy(hasUrlError = true))
            } else {
                onSave(draft.title, draft.description, tags, url)
            }
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(stringResource(R.string.bookmarks_save_changes))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagSuggestions(tags: List<String>, onTagClick: (String) -> Unit) {
    if (tags.isEmpty()) return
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
        tags.forEach { tag ->
            AssistChip(
                onClick = { onTagClick(tag) },
                label = { Text(text = "+ $tag", fontSize = 12.sp) },
                modifier = Modifier.height(28.dp),
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                border = null
            )
        }
    }
}

// endregion

// region Reading

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Details(bookmark: Bookmark, allFolders: List<Folder>) {
    Text(
        text = bookmark.title.ifEmpty { bookmark.url },
        fontSize = 18.sp,
        fontWeight = FontWeight.Medium
    )
    Text(
        text = bookmark.url,
        fontSize = 14.sp,
        color = MaterialTheme.colorScheme.primary
    )
    if (bookmark.description.isNotEmpty()) {
        Text(
            text = bookmark.description,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
        )
    }
    if (bookmark.tags.isNotEmpty()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            bookmark.tags.forEach { TagChip(it) }
        }
    }
    HorizontalDivider()
    Facts(bookmark, allFolders)
}

@Composable
private fun Facts(bookmark: Bookmark, allFolders: List<Folder>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DetailInfoRow(stringResource(R.string.bookmarks_click_count), "${bookmark.clickcount}")
        DetailInfoRow(stringResource(R.string.bookmarks_added), formatTimestamp(bookmark.added))
        bookmark.lastmodified?.let {
            DetailInfoRow(stringResource(R.string.bookmarks_last_modified), formatTimestamp(it))
        }
        if (!bookmark.available) {
            DetailInfoRow(
                label = stringResource(R.string.bookmarks_status),
                value = stringResource(R.string.bookmarks_unavailable),
                isError = true
            )
        }
        if (bookmark.archivedFile != null) {
            DetailInfoRow(stringResource(R.string.bookmarks_archived_mark), stringResource(R.string.bookmarks_yes))
        }
        val count = bookmark.folders.size
        if (count > 0) {
            val names = bookmark.folders.mapNotNull { allFolders.find(it)?.title }
                .ifEmpty { listOf(pluralStringResource(R.plurals.bookmarks_folder_count, count, count)) }
            DetailInfoRow(stringResource(R.string.bookmarks_in_folders), names.joinToString(", "))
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

// endregion

@Composable
private fun DeleteButton(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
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

@ThemePreviews
@Composable
private fun BookmarkDetailSheetPreview() {
    AppTheme {
        BookmarkDetailSheet(
            bookmark = PreviewBookmarks.full,
            availableTags = listOf("admin", "recipes"),
            allFolders = PreviewBookmarks.folders,
            onDismiss = {},
            onSave = { _, _, _, _ -> },
            onOpenUrl = {},
            onDelete = {}
        )
    }
}
