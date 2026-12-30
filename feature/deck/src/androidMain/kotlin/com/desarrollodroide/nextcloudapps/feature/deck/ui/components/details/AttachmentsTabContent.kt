package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.deck.R
import com.desarrollodroide.nextcloudapps.feature.deck.ui.LocalDeckSession
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.CardDetailsState
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.CardFileActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.NoCardActions
import com.desarrollodroide.nextcloudapps.feature.deck.ui.content.previewCard
import com.desarrollodroide.nextcloudapps.feature.deck.ui.models.TabItems
import com.desarrollodroide.nextcloudapps.feature.deck.utils.AttachmentUtils
import com.desarrollodroide.nextcloudapps.feature.ui.components.AuthenticatedAsyncImage
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConfirmDeleteDialog
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * The files of a card, and the buttons to add another one.
 *
 * @param header what goes above, inside the scroll of this tab.
 */
@Composable
fun AttachmentsTabContent(
    state: CardDetailsState,
    actions: CardFileActions,
    listState: LazyListState = rememberLazyListState(),
    header: @Composable () -> Unit = {}
) {
    // Its key and not the file, so that turning the device does not take the question off the screen.
    var deletingKey by rememberSaveable { mutableStateOf<String?>(null) }
    val files = state.files.items

    // A single list: the header is the first item and the states (loading, empty) go INSIDE it. Otherwise a card with
    // no files would be left without header, tabs and back arrow.
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { header() }
        when {
            state.files.showsSpinner -> item { TabSpinner() }
            files.isEmpty() -> item { EmptyFiles(state, actions) }
            else -> {
                items(files, key = { it.key }) { file ->
                    AttachmentItem(
                        attachment = file,
                        cardId = state.card.id,
                        onDelete = { deletingKey = file.key }.takeIf { state.canEdit },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    if (state.canEdit) AddFileButtons(state, actions)
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    // Deleting removes the attachment from the server for good, so ask first (cards, boards,
    // lists, folders, bookmarks, notes and feeds all do).
    files.find { it.key == deletingKey }?.let { file ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.deck_delete_attachment),
            // No half measures: the attachment leaves the server and is in no trash it could be restored from.
            text = stringResource(R.string.deck_will_be_removed_from_the_card_this_cant_be, file.name),
            onDismiss = { deletingKey = null },
            onConfirm = {
                deletingKey = null
                actions.onDelete(file)
            },
            icon = Icons.Outlined.Delete,
            textMaxLines = 3
        )
    }
}

/** The files of Deck and the ones shared from Files are numbered apart: the id alone could be of two of them. */
private val Attachment.key: String get() = "$type-$id"

private val Attachment.name: String get() = extendedData?.info?.basename ?: data

@Composable
private fun EmptyFiles(state: CardDetailsState, actions: CardFileActions) {
    Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                Icon(
                    imageVector = Icons.Outlined.AttachFile,
                    contentDescription = null,
                    modifier = Modifier.size(64.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(
                        if (state.files.loadFailed) {
                            R.string.deck_couldnt_load_attachments_check_your
                        } else {
                            R.string.deck_no_attachments_yet
                        }
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                if (state.canEdit) AddFileButtons(state, actions)
            }
        }
    }
}

/** The usual file picker, and pasting the image in the clipboard. */
@Composable
private fun AddFileButtons(state: CardDetailsState, actions: CardFileActions) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (state.isUploading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        AddFileButton(
            icon = Icons.Outlined.AttachFile,
            text = stringResource(R.string.deck_add_attachment),
            isEnabled = !state.isUploading,
            onClick = actions.onAdd
        )
        AddFileButton(
            icon = Icons.Outlined.ContentPaste,
            text = stringResource(
                if (state.canPasteImage) R.string.deck_paste_image else R.string.deck_no_image_in_clipboard
            ),
            // Dimmed, not hidden: it shows the option exists even when there is nothing to paste now.
            isEnabled = state.canPasteImage && !state.isUploading,
            onClick = actions.onPaste
        )
    }
}

@Composable
private fun AddFileButton(icon: ImageVector, text: String, isEnabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = isEnabled, modifier = Modifier.fillMaxWidth()) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(text)
    }
}

/** @param onDelete null if it cannot be deleted, and then there is no button. */
@Composable
private fun AttachmentItem(
    attachment: Attachment,
    cardId: Int,
    onDelete: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AttachmentPicture(attachment, cardId)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = attachment.name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatFileSize(attachment.extendedData?.filesize ?: 0L),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = stringResource(UiR.string.common_delete),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

/** The image itself, small, or the icon of its kind of file. */
@Composable
private fun AttachmentPicture(attachment: Attachment, cardId: Int) {
    val mimeType = attachment.extendedData?.mimetype.orEmpty()
    Box(
        modifier = Modifier
            .size(64.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
        contentAlignment = Alignment.Center
    ) {
        if (AttachmentUtils.isPreviewable(mimeType)) {
            val session = LocalDeckSession.current
            AuthenticatedAsyncImage(
                url = AttachmentUtils.buildAttachmentPreviewUrl(
                    serverUrl = session.serverUrl,
                    cardId = cardId,
                    attachment = attachment,
                    width = 200,
                    height = 200
                ),
                contentDescription = attachment.name,
                authToken = session.authHeader,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                showLoadingIndicator = false
            )
        } else {
            Icon(
                imageVector = getFileIcon(mimeType),
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

private fun getFileIcon(mimeType: String): ImageVector {
    return when {
        mimeType.startsWith("image/") -> Icons.Outlined.Image
        mimeType == "application/pdf" -> Icons.Outlined.PictureAsPdf
        mimeType.contains("document") || mimeType.contains("text") -> Icons.Outlined.Description
        else -> Icons.AutoMirrored.Outlined.InsertDriveFile
    }
}

private fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> "${bytes / (1024 * 1024)} MB"
    }
}

@Composable
private fun TabPreview(state: CardDetailsState) {
    AppTheme { AttachmentsTabContent(state, NoCardActions.files) }
}

@ThemePreviews
@Composable
private fun AttachmentsPreview() = TabPreview(previewCard.copy(isUploading = true))

@ThemePreviews
@Composable
private fun AttachmentsEmptyPreview() = TabPreview(previewCard.copy(files = TabItems(), canPasteImage = false))

@ThemePreviews
@Composable
private fun AttachmentsNotLoadedPreview() =
    TabPreview(previewCard.copy(files = TabItems(loadFailed = true), canEdit = false))
