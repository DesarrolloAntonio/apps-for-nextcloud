package com.desarrollodroide.nextcloudapps.feature.deck.ui.components.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.desarrollodroide.nextcloudapps.feature.deck.utils.AttachmentUtils
import com.desarrollodroide.nextcloudapps.feature.ui.components.AuthenticatedAsyncImage as AuthImage
import com.desarrollodroide.nextcloudapps.model.deck.Attachment
import com.desarrollodroide.nextcloudapps.ui.R as UiR

@Composable
fun AttachmentsTabContent(
    /**
     * What goes ABOVE the tab content (header, main action and the tabs themselves), drawn INSIDE
     * this tab's scroll.
     *
     * This is deliberate: if the header lives outside, it stays pinned and only the part below
     * scrolls, which on a phone is a small window. Drawn in here, the whole page scrolls and the
     * header moves up with it. Each tab has its own scroll, so each one has to draw it.
     */
    header: @Composable () -> Unit = {},
    /**
     * The tab's scroll state, hoisted: each tab keeps its position when you switch to another
     * and back.
     */
    listState: androidx.compose.foundation.lazy.LazyListState =
        androidx.compose.foundation.lazy.rememberLazyListState(),
    attachments: List<Attachment>,
    isLoading: Boolean,
    /** Loading failed; an empty list does not mean "there is none". */
    loadFailed: Boolean = false,
    serverUrl: String,
    authHeader: String,
    cardId: Int,
    onAddAttachment: () -> Unit,
    onDeleteAttachment: (Int) -> Unit,
    /** The board is shared without permission to edit. */
    readOnly: Boolean = false,
    /** Pastes an image from the clipboard. Null = it is not offered, and then the button is not drawn. */
    onPasteImage: (() -> Unit)? = null,
    /** An image is waiting in the clipboard; otherwise the button is dimmed. */
    canPasteImage: Boolean = false,
    isUploading: Boolean = false
) {
    // A single list: the header is the first item and the states (loading, empty) go INSIDE it. Otherwise a card with
    // no files would be left without header, tabs and back arrow.
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { header() }

        when {
            isLoading -> item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            attachments.isEmpty() -> item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AttachFile,
                                contentDescription = null,
                                modifier = Modifier.size(64.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = stringResource(
                                    if (loadFailed) {
                                        R.string.deck_couldnt_load_attachments_check_your
                                    } else {
                                        R.string.deck_no_attachments_yet
                                    }
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            if (!readOnly) AttachmentActions(
                                onAddAttachment = onAddAttachment,
                                onPasteImage = onPasteImage,
                                canPasteImage = canPasteImage,
                                isUploading = isUploading
                            )
                        }
                    }
                }
            }
            else -> {
                items(attachments) { attachment ->
                    AttachmentItem(
                        attachment = attachment,
                        serverUrl = serverUrl,
                        authHeader = authHeader,
                        cardId = cardId,
                        onDelete = if (readOnly) null else ({ onDeleteAttachment(attachment.id) }),
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    if (!readOnly) AttachmentActions(
                        onAddAttachment = onAddAttachment,
                        onPasteImage = onPasteImage,
                        canPasteImage = canPasteImage,
                        isUploading = isUploading
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

/**
 * The add buttons: the usual file picker and, if the platform offers it, pasting the image
 * in the clipboard.
 */
@Composable
private fun AttachmentActions(
    onAddAttachment: () -> Unit,
    onPasteImage: (() -> Unit)?,
    canPasteImage: Boolean,
    isUploading: Boolean
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (isUploading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        OutlinedButton(
            onClick = onAddAttachment,
            enabled = !isUploading,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Outlined.AttachFile,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.deck_add_attachment))
        }
        if (onPasteImage != null) {
            OutlinedButton(
                onClick = onPasteImage,
                // Dimmed, not hidden: it shows the option exists even when there is nothing to paste now.
                enabled = canPasteImage && !isUploading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentPaste,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    stringResource(
                        if (canPasteImage) {
                            R.string.deck_paste_image
                        } else {
                            R.string.deck_no_image_in_clipboard
                        }
                    )
                )
            }
        }
    }
}

@Composable
private fun AttachmentItem(
    attachment: Attachment,
    serverUrl: String,
    authHeader: String,
    cardId: Int,
    onDelete: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val fileName = attachment.extendedData?.info?.basename ?: attachment.data
    val fileSize = attachment.extendedData?.filesize ?: 0L
    // Deleting removes the attachment from the server for good, so ask first (cards, boards,
    // lists, folders, bookmarks, notes and feeds all do).
    var confirmingDelete by remember { mutableStateOf(false) }
    val mimeType = attachment.extendedData?.mimetype ?: ""
    val isImage = AttachmentUtils.isPreviewable(mimeType)

    Card(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Image preview or file icon on the left
            if (isImage) {
                val imageUrl = AttachmentUtils.buildAttachmentPreviewUrl(
                    serverUrl = serverUrl,
                    cardId = cardId,
                    attachment = attachment,
                    width = 200,
                    height = 200
                )

                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                ) {
                    AuthImage(
                        url = imageUrl,
                        contentDescription = fileName,
                        authToken = authHeader,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize(),
                        showLoadingIndicator = false,
                        showErrorIcon = true
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = getFileIcon(mimeType),
                        contentDescription = null,
                        modifier = Modifier.size(32.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // File info in the middle
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = fileName,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatFileSize(fileSize),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (onDelete != null) {
                IconButton(onClick = { confirmingDelete = true }) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = stringResource(UiR.string.common_delete),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }

    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text(stringResource(R.string.deck_delete_attachment)) },
            text = {
                Text(
                    // No half measures: the attachment leaves the server and is in no trash it could be restored
                    // from.
                    text = stringResource(R.string.deck_will_be_removed_from_the_card_this_cant_be, fileName),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingDelete = false
                        onDelete?.invoke()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(stringResource(UiR.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false }) {
                    Text(stringResource(UiR.string.common_cancel))
                }
            }
        )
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
