package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkAction
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark

/** A bookmark in the grid. In the list it is a [BookmarkCard]. */
@Composable
fun BookmarkGridCard(
    bookmark: Bookmark,
    onClick: () -> Unit,
    onActionClick: (BookmarkAction) -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    isBulkMode: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    /** Trash mode: shows Restore / Delete permanently instead of the normal menu. */
    inTrash: Boolean = false,
    /** Not uploaded to the server yet. */
    isPending: Boolean = false
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            // Same tag as the list row: so a test for "open bookmark N" works in the list AND in
            // the grid without duplicating.
            .testTag("bm_row_${bookmark.id}")
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        // 28dp like the list card: switching from grid to list must not change the shape of
        // the same bookmark.
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .squareOrTaller()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                if (isBulkMode) {
                    BookmarkCheckbox(bookmark.id, isSelected, onClick)
                } else {
                    BookmarkFavicon(
                        bookmark = bookmark,
                        imageSize = 26.dp,
                        letterSize = 20.sp,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f))
                    )
                    BookmarkMenuButton(
                        bookmark = bookmark,
                        inTrash = inTrash,
                        onActionClick = onActionClick,
                        modifier = Modifier.size(32.dp),
                        iconSize = 20.dp
                    )
                }
            }

            // No `weight`: a child with weight never goes past its share, and a long title would squash the domain.
            // The outer `SpaceBetween` centres it.
            TitleAndDomain(bookmark)

            Column {
                if (bookmark.tags.isNotEmpty()) {
                    Tags(bookmark.tags)
                    Spacer(modifier = Modifier.height(4.dp))
                }
                Marks(bookmark, isPending)
            }
        }
    }
}

@Composable
private fun TitleAndDomain(bookmark: Bookmark) {
    val domain = domainOf(bookmark.url)
    Column {
        Text(
            text = bookmark.title.ifEmpty { domain },
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = domain,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** The first tags, and how many more there are. */
@Composable
private fun Tags(tags: List<String>) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        val colors = MaterialTheme.colorScheme
        tags.take(MAX_TAGS).forEach { tag ->
            CardTag(tag, containerColor = colors.primary.copy(alpha = 0.1f), labelColor = colors.primary)
        }
        if (tags.size > MAX_TAGS) {
            CardTag(
                text = "+${tags.size - MAX_TAGS}",
                containerColor = colors.surfaceVariant,
                labelColor = colors.onSurfaceVariant
            )
        }
    }
}

private const val MAX_TAGS = 2

@Composable
private fun CardTag(text: String, containerColor: Color, labelColor: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(containerColor)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun Marks(bookmark: Bookmark, isPending: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (!bookmark.available) UnavailableIcon()
        if (bookmark.clickcount > 0) ClickCount(bookmark.clickcount, iconSize = 12.dp, fontSize = 10.sp)
        if (isPending) PendingLabel(Modifier.align(Alignment.CenterVertically))
    }
}

/**
 * At least square, taller if the content does not fit. With a plain `aspectRatio(1f)` and a large system font, a
 * two-line title takes all the room and the domain disappears.
 *
 * A `layout` and not `heightIn(min = …)` because the minimum is the width, which is only known when measuring. And not
 * intrinsics: the favicon is a `SubcomposeAsyncImage`, which does not support them.
 */
private fun Modifier.squareOrTaller(): Modifier = layout { measurable, constraints ->
    if (!constraints.hasBoundedWidth) {
        val placeable = measurable.measure(constraints)
        return@layout layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
    }
    val side = constraints.maxWidth
    val placeable = measurable.measure(
        constraints.copy(
            minWidth = side,
            minHeight = side.coerceIn(constraints.minHeight, constraints.maxHeight),
        )
    )
    layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
}

// region Previews

@ThemePreviews
@Composable
private fun BookmarkGridCardPreview() {
    AppTheme {
        // The narrowest the grid makes them.
        BookmarkGridCard(PreviewBookmarks.full, onClick = {}, onActionClick = {}, modifier = Modifier.width(160.dp))
    }
}

@ThemePreviews
@Composable
private fun BookmarkGridCardPendingPreview() {
    AppTheme {
        BookmarkGridCard(
            bookmark = PreviewBookmarks.broken.copy(clickcount = 7),
            onClick = {},
            onActionClick = {},
            modifier = Modifier.width(160.dp),
            isPending = true
        )
    }
}

@ThemePreviews
@Composable
private fun BookmarkGridCardSelectedPreview() {
    AppTheme {
        BookmarkGridCard(
            bookmark = PreviewBookmarks.bare,
            onClick = {},
            onActionClick = {},
            modifier = Modifier.width(160.dp),
            isSelected = true,
            isBulkMode = true
        )
    }
}

// endregion
