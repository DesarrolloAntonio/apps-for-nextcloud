package com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.desarrollodroide.nextcloudapps.bookmarks.R
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkAction
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark

/** A bookmark in the list. In the grid it is a [BookmarkGridCard]. */
@Composable
fun BookmarkCard(
    bookmark: Bookmark,
    onClick: () -> Unit,
    onActionClick: (BookmarkAction) -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    isBulkMode: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    /** When true, the card belongs to the trash screen and its menu only exposes
     *  Restore / Delete permanently. */
    inTrash: Boolean = false,
    /**
     * Tapping a tag on the card opens that tag, like on the web. Without a callback the tags are plain text, with no
     * ripple that promises an action.
     */
    onTagClick: ((String) -> Unit)? = null,
    /** Not uploaded to the server yet. */
    isPending: Boolean = false
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            // The id and not the title, which is typed by the user: it can repeat, and it changes when edited.
            .testTag("bm_row_${bookmark.id}")
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        // 28dp, like the note and Deck cards.
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            // surfaceContainer (one tint step above surface) so that the card stands out from the background.
            containerColor = when {
                isSelected -> MaterialTheme.colorScheme.primaryContainer
                bookmark.archivedFile != null -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                else -> MaterialTheme.colorScheme.surfaceContainer
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // End padding is smaller than start so the trailing ⋯ menu button (which
                // carries its own ~12dp touch-target padding) sits closer to the card
                // edge instead of looking adrift. Other text/content keep the 16dp inset.
                .padding(start = 16.dp, end = 4.dp, top = 16.dp, bottom = 16.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                if (isBulkMode) {
                    BookmarkCheckbox(bookmark.id, isSelected, onClick)
                } else {
                    BookmarkFavicon(
                        bookmark = bookmark,
                        imageSize = 24.dp,
                        letterSize = 17.sp,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            // A theme surface and not a wash of primary, which is barely distinguishable on
                            // `surfaceContainer`.
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = bookmark.title.ifEmpty { bookmark.url },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    DomainAndMarks(bookmark, isPending)
                    if (bookmark.description.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = bookmark.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!isBulkMode) BookmarkMenuButton(bookmark, inTrash, onActionClick)
            }

            if (bookmark.tags.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                // In selection mode the WHOLE card is a selection target: a tag that took the tap would change the
                // filter with bookmarks already selected.
                Tags(bookmark.tags, onTagClick = onTagClick.takeIf { !isBulkMode })
            }
        }
    }
}

/** What ticks a card while several are being selected. */
@Composable
internal fun BookmarkCheckbox(bookmarkId: Int, isSelected: Boolean, onClick: () -> Unit) {
    Checkbox(
        checked = isSelected,
        onCheckedChange = { onClick() },
        modifier = Modifier
            .size(40.dp)
            .testTag("bm_row_checkbox_$bookmarkId")
    )
}

/** How many times it has been opened. */
@Composable
internal fun ClickCount(count: Int, iconSize: Dp, fontSize: TextUnit) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = Icons.Default.TouchApp,
            contentDescription = null,
            modifier = Modifier.size(iconSize),
            tint = color
        )
        Text(text = "$count", fontSize = fontSize, color = color)
    }
}

/** The mark of a broken link. */
@Composable
internal fun UnavailableIcon() = MarkIcon(
    icon = Icons.Default.LinkOff,
    contentDescription = stringResource(R.string.bookmarks_unavailable),
    tint = MaterialTheme.colorScheme.error
)

@Composable
private fun MarkIcon(
    icon: ImageVector,
    contentDescription: String,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
) {
    Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        modifier = Modifier.size(14.dp),
        tint = tint
    )
}

@Composable
private fun DomainAndMarks(bookmark: Bookmark, isPending: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = domainOf(bookmark.url),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (bookmark.clickcount > 0) ClickCount(bookmark.clickcount, iconSize = 14.dp, fontSize = 12.sp)
        if (isPending) PendingLabel()
        if (!bookmark.available) UnavailableIcon()
        if (bookmark.archivedFile != null) {
            MarkIcon(Icons.Default.Archive, stringResource(R.string.bookmarks_archived_mark))
        }
        val folderCount = bookmark.folders.size
        if (folderCount > 1) {
            MarkIcon(
                icon = Icons.Default.FolderCopy,
                contentDescription = pluralStringResource(
                    R.plurals.bookmarks_in_folder_count,
                    folderCount,
                    folderCount
                )
            )
        }
    }
}

/** The first tags, and how many more there are. */
@Composable
private fun Tags(tags: List<String>, onTagClick: ((String) -> Unit)?) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        tags.take(MAX_TAGS).forEach { tag ->
            CardTag(
                text = tag,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                onClick = onTagClick?.let { { it(tag) } }
            )
        }
        if (tags.size > MAX_TAGS) {
            // "+N" does not filter by anything in particular: it is a count, not a control.
            CardTag(
                text = "+${tags.size - MAX_TAGS}",
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = null
            )
        }
    }
}

private const val MAX_TAGS = 3

/**
 * A card tag. With [onClick] it behaves like a chip; without it, it is just text with a background
 * (no ripple, no button role for TalkBack).
 */
@Composable
private fun CardTag(
    text: String,
    containerColor: Color,
    labelColor: Color,
    onClick: (() -> Unit)?
) {
    val base = Modifier
        .height(28.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(containerColor)
    Box(
        modifier = if (onClick != null) base.clickable(onClick = onClick) else base,
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
    }
}

// region Previews

@ThemePreviews
@Composable
private fun BookmarkCardPreview() {
    AppTheme { BookmarkCard(bookmark = PreviewBookmarks.full, onClick = {}, onActionClick = {}, isPending = true) }
}

// No title and no description: the card has to cope with the URL alone without leaving gaps.
@ThemePreviews
@Composable
private fun BookmarkCardBarePreview() {
    AppTheme { BookmarkCard(bookmark = PreviewBookmarks.bare, onClick = {}, onActionClick = {}) }
}

// Multi-selection mode, selected.
@ThemePreviews
@Composable
private fun BookmarkCardSelectedPreview() {
    AppTheme {
        BookmarkCard(
            bookmark = PreviewBookmarks.full,
            onClick = {},
            onActionClick = {},
            isSelected = true,
            isBulkMode = true
        )
    }
}

// endregion
