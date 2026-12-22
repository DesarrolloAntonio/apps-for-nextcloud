package com.desarrollodroide.nextcloudapps.feature.news.ui.components

import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import coil3.compose.SubcomposeAsyncImageContent
import com.desarrollodroide.nextcloudapps.common.utils.HtmlUtils
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImagePosition
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImageSize
import com.desarrollodroide.nextcloudapps.feature.ui.components.format
import com.desarrollodroide.nextcloudapps.feature.ui.image.OversizedImages
import com.desarrollodroide.nextcloudapps.feature.ui.image.isImageTooLarge
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import com.desarrollodroide.nextcloudapps.news.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@Composable
fun NewsItemCard(
    item: NewsItem,
    feedTitle: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    showThumbnails: Boolean = true,
    dimReadArticles: Boolean = false,
    imagePosition: ImagePosition = ImagePosition.RIGHT,
    imageSize: ImageSize = ImageSize.COMPACT
) {
    val cardAlpha = if (dimReadArticles && !item.unread) 0.6f else 1f

    Card(
        modifier = modifier
            .fillMaxWidth()
            .alpha(cardAlpha)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isSelected -> MaterialTheme.colorScheme.primaryContainer
                item.unread -> MaterialTheme.colorScheme.surfaceVariant
                else -> MaterialTheme.colorScheme.surface
            }
        )
    ) {
        val thumbnailUrl = remember(item) {
            getThumbnailUrl(item)
        }
        // An image the size cap does not let download leaves no gap: the row is drawn as an article without an image.
        // If the URL has already been rejected, from the first frame; if not, as soon as the rejection arrives. Any
        // other failure (no network, 404) keeps the broken image icon.
        var skippedBySizeCap by remember(thumbnailUrl) {
            mutableStateOf(thumbnailUrl != null && thumbnailUrl in OversizedImages.shared)
        }
        val onSkippedBySizeCap = { skippedBySizeCap = true }
        val showThumbnail = showThumbnails && thumbnailUrl != null && !skippedBySizeCap

        // For COMPACT size, use a different layout with preview in separate row
        if (imageSize == ImageSize.COMPACT && showThumbnail) {
            CompactLayoutCard(
                item = item,
                feedTitle = feedTitle,
                thumbnailUrl = thumbnailUrl!!,
                isSelected = isSelected,
                imagePosition = imagePosition,
                onSkippedBySizeCap = onSkippedBySizeCap
            )
        } else {
            // Standard layout for LARGE and SQUARE sizes
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically // Centered vertically
            ) {
                // Thumbnail on the LEFT with star badge
                if (showThumbnail && imagePosition == ImagePosition.LEFT) {
                    ThumbnailWithStarBadge(
                        thumbnailUrl = thumbnailUrl!!,
                        isStarred = item.starred,
                        badgeAlignment = Alignment.TopStart,
                        imageSize = imageSize,
                        onSkippedBySizeCap = onSkippedBySizeCap
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                }

                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    // Feed title row (the unread dot goes next to the article title)
                    feedTitle?.let { title ->
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                    }

                    // Article title with the unread dot inline on its left so it
                    // doesn't eat a line of its own (same pattern as CompactLayoutCard)
                    Row(verticalAlignment = Alignment.Top) {
                        if (item.unread) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = item.title ?: stringResource(R.string.news_no_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (item.unread) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Body preview
                    item.body?.let { body ->
                        val preview = HtmlUtils.stripHtmlTagsForPreview(body).take(100)
                        if (preview.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = preview,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Author and date
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item.author?.let { author ->
                            Text(
                                text = author,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Text(
                                text = " · ",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }

                        item.pubDate?.let { timestamp ->
                            Text(
                                text = formatRelativeDate(LocalResources.current, timestamp),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }

                // Thumbnail on the RIGHT with star badge
                if (showThumbnail && imagePosition == ImagePosition.RIGHT) {
                    Spacer(modifier = Modifier.width(12.dp))
                    ThumbnailWithStarBadge(
                        thumbnailUrl = thumbnailUrl!!,
                        isStarred = item.starred,
                        badgeAlignment = Alignment.TopEnd,
                        imageSize = imageSize,
                        onSkippedBySizeCap = onSkippedBySizeCap
                    )
                }

                // Star indicator when no thumbnail (like iOS)
                if (!showThumbnail && item.starred) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = stringResource(R.string.news_starred),
                        tint = Color(0xFFFFB300),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/**
 * Compact layout: First row has image + title/feed/date, second row has preview
 */
@Composable
private fun CompactLayoutCard(
    item: NewsItem,
    feedTitle: String?,
    thumbnailUrl: String,
    isSelected: Boolean,
    imagePosition: ImagePosition,
    onSkippedBySizeCap: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp)
    ) {
        // First row: image + (feedTitle / title with unread dot / metadata)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Thumbnail on the LEFT
            if (imagePosition == ImagePosition.LEFT) {
                ThumbnailWithStarBadge(
                    thumbnailUrl = thumbnailUrl,
                    isStarred = item.starred,
                    badgeAlignment = Alignment.TopStart,
                    imageSize = ImageSize.COMPACT,
                    onSkippedBySizeCap = onSkippedBySizeCap
                )
                Spacer(modifier = Modifier.width(12.dp))
            }

            // Title and metadata column
            Column(
                modifier = Modifier.weight(1f)
            ) {
                // Feed title row (the unread dot goes next to the article title)
                feedTitle?.let { title ->
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }

                // Article title with the unread dot inline on its left so the
                // dot sits exactly where the eye lands, not as a stray pip in
                // the corner of the card.
                Row(verticalAlignment = Alignment.Top) {
                    if (item.unread) {
                        Box(
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = item.title ?: stringResource(R.string.news_no_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (item.unread) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Author and date
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item.author?.let { author ->
                        Text(
                            text = author,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            text = " · ",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }

                    item.pubDate?.let { timestamp ->
                        Text(
                            text = formatRelativeDate(LocalResources.current, timestamp),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }

            // Thumbnail on the RIGHT
            if (imagePosition == ImagePosition.RIGHT) {
                Spacer(modifier = Modifier.width(12.dp))
                ThumbnailWithStarBadge(
                    thumbnailUrl = thumbnailUrl,
                    isStarred = item.starred,
                    badgeAlignment = Alignment.TopEnd,
                    imageSize = ImageSize.COMPACT,
                    onSkippedBySizeCap = onSkippedBySizeCap
                )
            }
        }

        // Second row: Body preview (full width)
        item.body?.let { body ->
            val preview = HtmlUtils.stripHtmlTagsForPreview(body).take(150)
            if (preview.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Thumbnail image with an optional star badge overlay (iOS-style)
 */
@Composable
private fun ThumbnailWithStarBadge(
    thumbnailUrl: String,
    isStarred: Boolean,
    badgeAlignment: Alignment,
    imageSize: ImageSize = ImageSize.COMPACT,
    onSkippedBySizeCap: () -> Unit
) {
    Box {
        ThumbnailImage(
            thumbnailUrl = thumbnailUrl,
            imageSize = imageSize,
            onSkippedBySizeCap = onSkippedBySizeCap
        )

        // Star badge overlay
        if (isStarred) {
            Box(
                modifier = Modifier
                    .align(badgeAlignment)
                    .offset(
                        x = if (badgeAlignment == Alignment.TopEnd) 4.dp else (-4).dp,
                        y = (-4).dp
                    )
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = stringResource(R.string.news_starred),
                    tint = Color(0xFFFFB300),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun ThumbnailImage(
    thumbnailUrl: String,
    imageSize: ImageSize = ImageSize.COMPACT,
    onSkippedBySizeCap: () -> Unit
) {
    // Calculate dimensions based on image size setting
    val dimensions = when (imageSize) {
        ImageSize.COMPACT -> 56.dp to 56.dp      // Small thumbnail
        ImageSize.LARGE -> 140.dp to 90.dp       // Rectangular landscape image
        ImageSize.SQUARE -> 90.dp to 90.dp       // Square thumbnail (same height as Large)
    }

    SubcomposeAsyncImage(
        model = thumbnailUrl,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(width = dimensions.first, height = dimensions.second)
            .clip(RoundedCornerShape(8.dp)),
        loading = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp
                )
            }
        },
        error = { state ->
            // Rejected by the cap: draw nothing, not even the icon (the row removes it on the next frame).
            if (!state.result.throwable.isImageTooLarge()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.BrokenImage,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        },
        success = {
            SubcomposeAsyncImageContent()
        },
        onError = { state ->
            if (state.result.throwable.isImageTooLarge()) onSkippedBySizeCap()
        }
    )
}

/**
 * Formats timestamp as relative date (e.g., "2 hours ago", "Yesterday")
 */
@OptIn(ExperimentalTime::class)
private fun formatRelativeDate(resources: Resources, timestamp: Long): String {
    return try {
        val instant = Instant.fromEpochSeconds(timestamp)
        val now = kotlin.time.Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        val localDateTime = instant.toLocalDateTime(TimeZone.currentSystemDefault())

        // Calculate difference in days
        val daysDiff = (now.date.toEpochDays() - localDateTime.date.toEpochDays()).toLong()

        // For same day, calculate hours/minutes
        if (daysDiff == 0L) {
            val hoursDiff = now.hour - localDateTime.hour
            val minutesDiff = (now.hour * 60 + now.minute) - (localDateTime.hour * 60 + localDateTime.minute)

            return when {
                minutesDiff < 1 -> resources.getString(R.string.news_just_now)
                minutesDiff < 60 -> resources.getString(R.string.news_minutes_ago, minutesDiff)
                hoursDiff < 24 -> resources.getString(R.string.news_hours_ago, hoursDiff)
                else -> resources.getString(UiR.string.common_today)
            }
        }

        when {
            daysDiff == 1L -> resources.getString(R.string.news_yesterday)
            daysDiff < 7L -> resources.getString(R.string.news_days_ago, daysDiff)
            localDateTime.year == now.year -> {
                localDateTime.date.format("d MMM")
            }
            else -> {
                "${localDateTime.day}/${localDateTime.month.number}/${localDateTime.year}"
            }
        }
    } catch (e: Exception) {
        ""
    }
}

/**
 * Gets the thumbnail URL for a news item.
 * Priority: mediaThumbnail > enclosureLink (if image) > first image from body
 */
private fun getThumbnailUrl(item: NewsItem): String? {
    // 1. Try mediaThumbnail first
    if (!item.mediaThumbnail.isNullOrBlank()) {
        return item.mediaThumbnail
    }

    // 2. Try enclosureLink if it's an image
    if (!item.enclosureLink.isNullOrBlank() &&
        item.enclosureMime?.startsWith("image/") == true) {
        return item.enclosureLink
    }

    // 3. Extract first image from body HTML
    if (!item.body.isNullOrBlank()) {
        return HtmlUtils.extractFirstImageUrl(item.body!!)
    }

    return null
}

private val previewItem = NewsItem(
    id = 1,
    guid = "g1",
    guidHash = "h1",
    url = "https://example.org/article",
    title = "Nextcloud 33 adds one-time QR sign-in",
    author = "Editorial team",
    pubDate = 1_756_000_000L,
    body = "The new flow exchanges a one-time token for an app password.",
    feedId = 7,
    unread = true
)

@Preview
@Composable
fun NewsItemCardUnreadPreview() {
    MaterialTheme {
        NewsItemCard(item = previewItem, feedTitle = "Nextcloud Blog", onClick = {})
    }
}

// Read with the dim option on: this is the pair to look at together, tuned by eye.
@Preview
@Composable
fun NewsItemCardReadDimmedPreview() {
    MaterialTheme {
        NewsItemCard(
            item = previewItem.copy(unread = false),
            feedTitle = "Nextcloud Blog",
            onClick = {},
            dimReadArticles = true
        )
    }
}

// Starred, no thumbnails and a long title: the three cases that stretch the card.
@Preview
@Composable
fun NewsItemCardStarredNoThumbnailPreview() {
    MaterialTheme {
        NewsItemCard(
            item = previewItem.copy(
                starred = true,
                title = "A deliberately long headline to check where the card truncates it " +
                    "and whether the rest of the row still lines up"
            ),
            feedTitle = "A feed with an equally long name",
            onClick = {},
            showThumbnails = false
        )
    }
}
