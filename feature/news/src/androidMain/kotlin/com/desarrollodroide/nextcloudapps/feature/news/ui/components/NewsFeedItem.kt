package com.desarrollodroide.nextcloudapps.feature.news.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import coil3.compose.SubcomposeAsyncImageContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.ListGroupPosition
import com.desarrollodroide.nextcloudapps.feature.ui.components.connectedListItemShape
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.news.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * A feed in the sidebar.
 *
 * @param searchResultCount how many of its articles the search has found, or null when nothing is being searched: then
 *   it says how many there are to read.
 * @param position where it falls in its folder. A loose one is a block by itself.
 */
@Composable
fun NewsFeedItem(
    feed: NewsFeed,
    isSelected: Boolean,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    searchResultCount: Int? = null,
    position: ListGroupPosition = ListGroupPosition.Single
) {
    val count = searchResultCount ?: feed.unreadCount
    val colors = MaterialTheme.colorScheme

    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        // Tighter corners than the folder cards (20dp and not 28dp), so that the feeds inside look subordinate.
        shape = connectedListItemShape(position, fullCorner = 20.dp),
        // Lighter than the folder card, `surfaceContainer`: they read as a recessed list inside it.
        color = if (isSelected) colors.primaryContainer else colors.surfaceContainerLow
    ) {
        ListItem(
            leadingContent = {
                Surface(
                    modifier = Modifier.size(36.dp),
                    shape = cookieLikeShape,
                    color = colors.surfaceContainerHighest
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        FeedFavicon(
                            url = feed.faviconLink,
                            tint = if (isSelected) colors.onPrimaryContainer else colors.primary
                        )
                    }
                }
            },
            headlineContent = {
                Text(
                    text = feed.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (count > 0) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            trailingContent = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CountPill(count, isResult = searchResultCount != null)
                    FeedMenu(onRename, onMove, onDelete)
                }
            },
            colors = ListItemDefaults.colors(
                containerColor = Color.Transparent,
                headlineColor = if (isSelected) colors.onPrimaryContainer else colors.onSurface
            )
        )
    }
}

@Composable
private fun FeedMenu(onRename: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit) {
    RowMenu(contentDescription = stringResource(R.string.news_feed_options)) { close ->
        RenameMenuItem(onClick = { close(); onRename() })
        AppDropdownMenuItem(
            text = stringResource(UiR.string.common_move_to_folder),
            icon = Icons.AutoMirrored.Filled.DriveFileMove,
            onClick = { close(); onMove() }
        )
        AppDropdownMenuItem(
            text = stringResource(R.string.news_unsubscribe),
            icon = Icons.Default.Delete,
            isDestructive = true,
            onClick = { close(); onDelete() }
        )
    }
}

/** The ⋮ of a row of the sidebar, with its menu. */
@Composable
internal fun RowMenu(contentDescription: String, items: @Composable (close: () -> Unit) -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { isOpen = true }, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = contentDescription,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        AppDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            items { isOpen = false }
        }
    }
}

@Composable
internal fun RenameMenuItem(onClick: () -> Unit) {
    AppDropdownMenuItem(
        text = stringResource(UiR.string.common_rename),
        icon = Icons.Outlined.DriveFileRenameOutline,
        accent = AppMenuAccent.Green,
        onClick = onClick
    )
}

/** The icon of the site or, without one, the one of RSS. */
@Composable
private fun FeedFavicon(url: String?, tint: Color) {
    val rssIcon = @Composable {
        Icon(
            imageVector = Icons.Default.RssFeed,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(FAVICON_SIZE)
        )
    }
    if (url.isNullOrBlank()) {
        rssIcon()
    } else {
        SubcomposeAsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(FAVICON_SIZE).clip(RoundedCornerShape(4.dp)),
            loading = { rssIcon() },
            error = { rssIcon() },
            success = { SubcomposeAsyncImageContent() }
        )
    }
}

private val FAVICON_SIZE = 18.dp

/** Asymmetric rounded shape that approximates the M3 Expressive `Cookie4Sided` at small avatar sizes. */
internal val cookieLikeShape: Shape = RoundedCornerShape(
    topStart = CornerSize(18.dp),
    topEnd = CornerSize(14.dp),
    bottomEnd = CornerSize(18.dp),
    bottomStart = CornerSize(14.dp)
)

/** Where the row [index] falls in a group of [size], which is drawn as a single block. */
internal fun positionOf(index: Int, size: Int): ListGroupPosition = when {
    size == 1 -> ListGroupPosition.Single
    index == 0 -> ListGroupPosition.Top
    index == size - 1 -> ListGroupPosition.Bottom
    else -> ListGroupPosition.Middle
}
