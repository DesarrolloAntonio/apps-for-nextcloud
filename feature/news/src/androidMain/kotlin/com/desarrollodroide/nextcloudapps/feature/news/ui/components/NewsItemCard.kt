package com.desarrollodroide.nextcloudapps.feature.news.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.news.ui.content.articleAge
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ArticlePreview
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImagePosition
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImageSize
import com.desarrollodroide.nextcloudapps.feature.ui.image.OversizedImages
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import com.desarrollodroide.nextcloudapps.news.R

/**
 * An article in the list.
 *
 * @param feedTitle null where every article is of the same feed.
 */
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
    val preview = remember(item) { ArticlePreview(item) }
    val imageUrl = remember(preview) { preview.thumbnailUrl }
    // An image the size cap does not let download leaves no gap: the row is drawn as an article without an image.
    // If the URL has already been rejected, from the first frame; if not, as soon as the rejection arrives. Any
    // other failure (no network, 404) keeps the broken image icon.
    var isTooLarge by remember(imageUrl) { mutableStateOf(imageUrl != null && imageUrl in OversizedImages.shared) }
    val shownImage = imageUrl.takeIf { showThumbnails && !isTooLarge }
    val thumbnail: @Composable (url: String) -> Unit = { url ->
        ArticleThumbnail(url, item.starred, imagePosition, imageSize, onTooLarge = { isTooLarge = true })
    }
    // Beside a small image the summary would be too narrow: it goes below, across the whole card.
    val isSummaryBelow = shownImage != null && imageSize == ImageSize.COMPACT

    Card(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (dimReadArticles && !item.unread) 0.6f else 1f)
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
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (shownImage != null && imagePosition == ImagePosition.LEFT) {
                    thumbnail(shownImage)
                    Spacer(modifier = Modifier.width(12.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    feedTitle?.let { FeedName(it, isSelected) }
                    ArticleTitle(item.title, item.unread, isSelected)
                    if (!isSummaryBelow) ArticleSummary(preview, maxLength = 100, spaceAbove = 4.dp, isSelected)
                    Spacer(modifier = Modifier.height(4.dp))
                    AuthorAndAge(item.author, item.pubDate, isSelected)
                }
                if (shownImage != null && imagePosition == ImagePosition.RIGHT) {
                    Spacer(modifier = Modifier.width(12.dp))
                    thumbnail(shownImage)
                }
                if (shownImage == null && item.starred) {
                    Spacer(modifier = Modifier.width(8.dp))
                    ArticleStar(size = 16.dp)
                }
            }
            if (isSummaryBelow) ArticleSummary(preview, maxLength = 150, spaceAbove = 8.dp, isSelected)
        }
    }
}

@Composable
private fun FeedName(name: String, isSelected: Boolean) {
    Text(
        text = name,
        style = MaterialTheme.typography.labelSmall,
        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
    Spacer(modifier = Modifier.height(2.dp))
}

/** The title, with the dot of the unread ones on its left: where the eye lands, and without a line of its own. */
@Composable
private fun ArticleTitle(title: String?, isUnread: Boolean, isSelected: Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.Top) {
        if (isUnread) {
            Box(
                modifier = Modifier
                    .padding(top = 6.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(colors.primary)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = title ?: stringResource(R.string.news_no_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (isUnread) FontWeight.Bold else FontWeight.Normal,
            color = if (isSelected) colors.onPrimaryContainer else colors.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ArticleSummary(preview: ArticlePreview, maxLength: Int, spaceAbove: Dp, isSelected: Boolean) {
    val summary = remember(preview, maxLength) { preview.summary(maxLength) }
    if (summary.isBlank()) return
    Text(
        text = summary,
        style = MaterialTheme.typography.bodySmall,
        color = secondaryColor(isSelected),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = spaceAbove)
    )
}

@Composable
private fun AuthorAndAge(author: String?, pubDate: Long?, isSelected: Boolean) {
    val style = MaterialTheme.typography.bodySmall
    val color = secondaryColor(isSelected)
    Row(verticalAlignment = Alignment.CenterVertically) {
        author?.let {
            Text(
                text = it,
                style = style,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Text(text = " · ", style = style, color = color)
        }
        pubDate?.let { Text(text = articleAge(it), style = style, color = color) }
    }
}

@Composable
private fun secondaryColor(isSelected: Boolean) = if (isSelected) {
    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
} else {
    MaterialTheme.colorScheme.onSurfaceVariant
}

@ThemePreviews
@Composable
private fun NewsItemCardUnreadPreview() {
    AppTheme { NewsItemCard(item = previewArticle, feedTitle = "Nextcloud Blog", onClick = {}) }
}

// Read with the dim option on: this is the pair to look at together, tuned by eye.
@ThemePreviews
@Composable
private fun NewsItemCardReadDimmedPreview() {
    AppTheme {
        NewsItemCard(
            item = previewArticle.copy(unread = false),
            feedTitle = "Nextcloud Blog",
            onClick = {},
            dimReadArticles = true
        )
    }
}

// Starred, no thumbnails and a long title: the three cases that stretch the card.
@ThemePreviews
@Composable
private fun NewsItemCardStarredNoThumbnailPreview() {
    AppTheme {
        NewsItemCard(
            item = previewArticle.copy(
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

// With an image, small and large: the summary changes place.
@ThemePreviews
@Composable
private fun NewsItemCardWithImagePreview() {
    val item = previewArticle.copy(mediaThumbnail = "https://example.org/cover.jpg", starred = true)
    AppTheme {
        Column {
            NewsItemCard(item = item, feedTitle = "Nextcloud Blog", onClick = {})
            Spacer(modifier = Modifier.height(8.dp))
            NewsItemCard(item = item, feedTitle = null, onClick = {}, isSelected = true, imageSize = ImageSize.LARGE)
        }
    }
}
