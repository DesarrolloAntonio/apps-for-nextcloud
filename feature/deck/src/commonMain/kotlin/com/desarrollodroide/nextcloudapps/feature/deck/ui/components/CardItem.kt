package com.desarrollodroide.nextcloudapps.feature.deck.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.deck.utils.AttachmentUtils
import com.desarrollodroide.nextcloudapps.model.deck.Card
import org.jetbrains.compose.ui.tooling.preview.Preview
import com.desarrollodroide.nextcloudapps.feature.deck.previewdata.DeckPreviewData
import org.koin.compose.koinInject
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import com.desarrollodroide.nextcloudapps.network.ktor.SessionInfo
import com.desarrollodroide.nextcloudapps.feature.ui.components.AuthenticatedAsyncImage as AuthImage
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@OptIn(ExperimentalEncodingApi::class)
@Composable
fun CardItem(
    card: Card,
    boardId: Int = 0,
    isCompact: Boolean = false,
    showImages: Boolean = true,
    maxImageCount: Int = 3,
    onClick: () -> Unit
) {
    val networkSession: NextcloudNetworkSession = koinInject()
    val sessionInfo = remember { networkSession.getSessionInfo() }
    val imageAttachments = remember(card.attachments) {
        AttachmentUtils.getPreviewImages(card.attachments, maxImageCount)
    }
    val hasImages = imageAttachments.isNotEmpty()
    val authToken = remember(sessionInfo) {
        "Basic ${Base64.encode("${sessionInfo.username}:${sessionInfo.appPassword}".encodeToByteArray())}"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        shape = RoundedCornerShape(8.dp),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 0.dp
        )
    ) {
        Column {
            // Image preview section
            if (showImages && hasImages && boardId != 0) {
                ImagePreviewSection(
                    imageAttachments = imageAttachments,
                    card = card,
                    boardId = boardId,
                    sessionInfo = sessionInfo,
                    authToken = authToken,
                    isCompact = isCompact
                )
            }

            // Card content section
            CardContentSection(
                card = card,
                isCompact = isCompact,
                hasImages = hasImages,
                showImages = showImages,
                maxImageCount = maxImageCount
            )
        }
    }
}

@Composable
private fun ImagePreviewSection(
    imageAttachments: List<com.desarrollodroide.nextcloudapps.model.deck.Attachment>,
    card: Card,
    boardId: Int,
    sessionInfo: SessionInfo,
    authToken: String,
    isCompact: Boolean
) {
    val imageHeight = if (isCompact) 80 else 120
    val imagePreviewWidth = if (isCompact) 200 else 400

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(imageHeight.dp)
            .then(
                if (isCompact) {
                    Modifier.background(MaterialTheme.colorScheme.surface)
                } else {
                    Modifier
                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                }
            ),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        imageAttachments.forEach { attachment ->
            val imageUrl = AttachmentUtils.buildAttachmentPreviewUrl(
                serverUrl = sessionInfo.baseUrl,
                boardId = boardId,
                stackId = card.stackId,
                cardId = card.id,
                attachmentId = attachment.id,
                attachment = attachment,
                width = imagePreviewWidth,
                height = imageHeight
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(imageHeight.dp)
                    .clip(
                        RoundedCornerShape(
                            topStart = if (imageAttachments.indexOf(attachment) == 0) 8.dp else 0.dp,
                            topEnd = if (imageAttachments.indexOf(attachment) == imageAttachments.size - 1) 8.dp else 0.dp
                        )
                    )
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                AuthImage(
                    url = imageUrl,
                    contentDescription = if (isCompact) "Card attachment" else "Card cover image",
                    authToken = authToken,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                    showLoadingIndicator = !isCompact,
                    showErrorIcon = false
                )
            }
        }
    }
}

@Composable
private fun CardContentSection(
    card: Card,
    isCompact: Boolean,
    hasImages: Boolean,
    showImages: Boolean,
    maxImageCount: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        verticalAlignment = if (isCompact) Alignment.CenterVertically else Alignment.Top
    ) {
        // Document icon (only for non-compact mode)
        if (!isCompact) {
            Text(
                text = "📄",
                fontSize = 16.sp,
                modifier = Modifier.padding(end = 8.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f)
        ) {
            // Card title
            Text(
                text = card.title,
                style = if (isCompact) {
                    MaterialTheme.typography.bodyMedium
                } else {
                    MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp)
                },
                fontWeight = if (isCompact) FontWeight.Medium else FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (isCompact) 1 else 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 20.sp
            )

            // Description (only for non-compact mode)
            if (!isCompact && !card.description.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = card.description!!,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Indicators section
            Spacer(modifier = Modifier.height(if (isCompact) 4.dp else 8.dp))

            if (isCompact) {
                CompactIndicators(
                    card = card,
                    hasImages = hasImages,
                    showImages = showImages,
                    maxImageCount = maxImageCount
                )
            } else {
                CardIndicators(card = card)
            }
        }

        // More button (only for compact mode)
        if (isCompact) {
            IconButton(
                onClick = { /* TODO: Card options */ },
                modifier = Modifier.size(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "More options",
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun CompactIndicators(
    card: Card,
    hasImages: Boolean,
    showImages: Boolean,
    maxImageCount: Int
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 4.dp)
    ) {
        // Labels count
        val labelsList = card.labels
        if (!labelsList.isNullOrEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Label,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = labelsList.size.toString(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Due date
        card.duedate?.let {
            Icon(
                imageVector = Icons.Default.CalendarToday,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Attachment count (if not showing images or has more than displayed)
        val totalAttachments = card.attachmentCount ?: 0
        if (totalAttachments > 0 && (!showImages || !hasImages || totalAttachments > maxImageCount)) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (hasImages) Icons.Default.Image else Icons.Default.AttachFile,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                    text = if (showImages && hasImages && totalAttachments > maxImageCount) {
                        "+${totalAttachments - maxImageCount}"
                    } else {
                        totalAttachments.toString()
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Preview
@Composable
fun CardItemCompactPreview() {
    MaterialTheme {
        CardItem(
            card = DeckPreviewData.sampleCard,
            isCompact = true,
            onClick = {}
        )
    }
}

@Preview
@Composable
fun CardItemNormalPreview() {
    MaterialTheme {
        Box(
            modifier = Modifier
                .padding(16.dp)
                .background(MaterialTheme.colorScheme.background)
        ) {
            CardItem(
                card = DeckPreviewData.sampleCard,
                isCompact = false,
                onClick = {}
            )
        }
    }
}

@Preview
@Composable
fun CardItemCompactSimplePreview() {
    MaterialTheme {
        CardItem(
            card = DeckPreviewData.sampleCardSimple,
            isCompact = true,
            onClick = {}
        )
    }
}

@Preview
@Composable
fun CardItemNormalSimplePreview() {
    MaterialTheme {
        Box(
            modifier = Modifier
                .padding(16.dp)
                .background(MaterialTheme.colorScheme.background)
        ) {
            CardItem(
                card = DeckPreviewData.sampleCardSimple,
                isCompact = false,
                onClick = {}
            )
        }
    }
}
