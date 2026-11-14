package com.desarrollodroide.nextcloudapps.feature.news.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.FolderTapBehavior
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.ListGroupPosition
import com.desarrollodroide.nextcloudapps.feature.ui.components.connectedListItemShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import coil3.compose.SubcomposeAsyncImageContent
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsFolder
import com.desarrollodroide.nextcloudapps.common.utils.compactCount

/**
 * @param feed The feed to display
 * @param isSelected Whether the feed is currently selected
 * @param onClick Callback when the feed is clicked
 * @param searchResultCount When searching, shows this count instead of unreadCount. Null means no search active.
 * @param modifier Modifier for the composable
 */
@Composable
fun NewsFeedItem(
    feed: NewsFeed,
    isSelected: Boolean,
    onClick: () -> Unit,
    searchResultCount: Int? = null,
    position: ListGroupPosition = ListGroupPosition.Single,
    // Mismo patrón que [NewsFolderItem]: el ⋮ sólo sale si hay algo cableado, así que los
    // llamantes viejos (y las previews) siguen igual.
    onRename: (() -> Unit)? = null,
    onMove: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    // When searching, use search result count; otherwise use unread count
    val displayCount = searchResultCount ?: feed.unreadCount
    val isSearching = searchResultCount != null
    var menuExpanded by remember { mutableStateOf(false) }
    val hasMenu = onRename != null || onMove != null || onDelete != null

    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        // Connected group shape so the feeds inside a folder read as one
        // sub-block. Slightly tighter corners than the folder cards (max
        // 20dp vs 28dp) so they still look subordinate.
        shape = connectedListItemShape(position, fullCorner = 20.dp),
        color = if (isSelected)
            MaterialTheme.colorScheme.primaryContainer
        else
            // Lighter than the folder card (surfaceContainer) so feeds read
            // as a recessed sub-list inside the parent.
            MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        ListItem(
            leadingContent = {
                Surface(
                    modifier = Modifier.size(36.dp),
                    shape = cookieLikeShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        FeedFavicon(
                            faviconLink = feed.faviconLink,
                            isSelected = isSelected,
                            size = 18
                        )
                    }
                }
            },
            headlineContent = {
                Text(
                    text = feed.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (displayCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            trailingContent = if (displayCount > 0 || hasMenu) {
                {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (displayCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (isSearching)
                                    MaterialTheme.colorScheme.tertiary
                                else
                                    MaterialTheme.colorScheme.primary
                            ) {
                                Text(
                                    text = compactCount(displayCount),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSearching)
                                        MaterialTheme.colorScheme.onTertiary
                                    else
                                        MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (hasMenu) {
                            Box {
                                IconButton(
                                    onClick = { menuExpanded = true },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "Feed options",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                AppDropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false }
                                ) {
                                    if (onRename != null) {
                                        AppDropdownMenuItem(
                                            text = "Rename",
                                            icon = Icons.Outlined.DriveFileRenameOutline,
                                            accent = AppMenuAccent.Green,
                                            onClick = {
                                                menuExpanded = false
                                                onRename()
                                            }
                                        )
                                    }
                                    if (onMove != null) {
                                        AppDropdownMenuItem(
                                            text = "Move to folder",
                                            icon = Icons.AutoMirrored.Filled.DriveFileMove,
                                            onClick = {
                                                menuExpanded = false
                                                onMove()
                                            }
                                        )
                                    }
                                    if (onDelete != null) {
                                        AppDropdownMenuItem(
                                            text = "Unsubscribe",
                                            icon = Icons.Default.Delete,
                                            isDestructive = true,
                                            onClick = {
                                                menuExpanded = false
                                                onDelete()
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else null,
            colors = ListItemDefaults.colors(
                containerColor = Color.Transparent,
                headlineColor = if (isSelected)
                    MaterialTheme.colorScheme.onPrimaryContainer
                else
                    MaterialTheme.colorScheme.onSurface
            )
        )
    }
}

/**
 * @param folder The folder to display
 * @param feedsInFolder List of feeds belonging to this folder
 * @param isSelected Whether the folder is currently selected
 * @param isExpanded Whether the folder is expanded to show feeds
 * @param onFolderClick Callback when the folder is clicked
 * @param onFeedClick Callback when a feed inside the folder is clicked
 * @param selectedFeed Currently selected feed (for highlighting)
 * @param searchResultCountByFeed When searching, map of feedId to result count. Empty map means no search active.
 * @param modifier Modifier for the composable
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NewsFolderItem(
    folder: NewsFolder,
    feedsInFolder: List<NewsFeed>,
    isSelected: Boolean,
    isExpanded: Boolean,
    onFolderClick: () -> Unit,
    /**
     * QA-A4-06: **abrir** la carpeta —ver todos sus artículos juntos—. El tap sólo pliega y
     * despliega, así que sin esto `SelectFolder` y `MarkFolderRead` estaban muertos en Android: no
     * había forma de llegar a los artículos de una carpeta. Y los ajustes ya prometían el gesto:
     * «Long press to view all its articles».
     */
    onFolderLongClick: (() -> Unit)? = null,
    /**
     * QA-A4-07: el ajuste «Expand folder by tapping» se guardaba y **nadie lo leía**, así que
     * *Chevron only* no hacía nada. Aquí decide qué hace el toque en la fila.
     */
    tapBehavior: FolderTapBehavior = FolderTapBehavior.ENTIRE_ROW,
    onFeedClick: (NewsFeed) -> Unit,
    selectedFeed: NewsFeed?,
    searchResultCountByFeed: Map<Long, Int> = emptyMap(),
    position: ListGroupPosition = ListGroupPosition.Single,
    onRename: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onFeedRename: ((NewsFeed) -> Unit)? = null,
    onFeedMove: ((NewsFeed) -> Unit)? = null,
    onFeedDelete: ((NewsFeed) -> Unit)? = null,
    /**
     * F27 (QA 2026-11-13): en la primera sincronización las carpetas llegan antes que sus feeds y
     * cada una decía «0 feeds» un momento. Mientras tanto no se afirma el número.
     */
    countStillLoading: Boolean = false,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val isSearching = searchResultCountByFeed.isNotEmpty()
    // When searching, show total search results for feeds in this folder
    // Otherwise show total unread count
    val totalUnread = if (isSearching) {
        feedsInFolder.sumOf { searchResultCountByFeed[it.id] ?: 0 }
    } else {
        feedsInFolder.sumOf { it.unreadCount }
    }
    val feedCount = feedsInFolder.size

    // Animated rotation for chevron
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = tween(durationMillis = 300),
        label = "chevronRotation"
    )

    Column(modifier = modifier) {
        // Main folder card — M3 Expressive ListItem pattern:
        //  - Surface wrapper provides shape + container colour
        //  - ListItem provides canonical heights/padding/typography colours
        //  - Leading slot uses a MaterialShape "cookie" disk for the
        //    organic, expressive feel from the M3 lists guidelines.
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    // *Entire row*: el toque pliega y la pulsación larga abre.
                    // *Chevron only*: el toque abre y de plegar se encarga el chevrón.
                    onClick = if (tapBehavior == FolderTapBehavior.CHEVRON_ONLY) {
                        { onFolderLongClick?.invoke() ?: Unit }
                    } else {
                        onFolderClick
                    },
                    onLongClick = if (tapBehavior == FolderTapBehavior.CHEVRON_ONLY) {
                        null
                    } else {
                        onFolderLongClick
                    },
                    onLongClickLabel = "Open folder"
                ),
            // M3 Expressive "connected list" group shape: full corners on
            // the outer edges of the group, tight corners where it meets
            // siblings. Reads as a single block rather than independent
            // cards. See `connectedListItemShape` doc.
            shape = connectedListItemShape(position),
            color = if (isSelected)
                MaterialTheme.colorScheme.primaryContainer
            else
                MaterialTheme.colorScheme.surfaceContainer
        ) {
            ListItem(
                leadingContent = {
                    // M3 Expressive mosaic: pick shape AND colour pair from
                    // a deterministic palette based on folder id so the list
                    // reads as a hand-crafted set, like the M3 list reference.
                    val tile = rememberFolderTile(folder.id)
                    Surface(
                        modifier = Modifier.size(48.dp),
                        shape = tile.shape,
                        color = tile.container
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = null,
                                tint = tile.onContainer,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                },
                headlineContent = {
                    Text(
                        text = folder.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                supportingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.RssFeed,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (countStillLoading) "Syncing…" else "$feedCount ${if (feedCount == 1) "feed" else "feeds"}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                trailingContent = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (totalUnread > 0) {
                            // Pill badge with primary fill — restored after
                            // the migration to ListItem so the count keeps
                            // its visual weight.
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (isSearching)
                                    MaterialTheme.colorScheme.tertiary
                                else
                                    MaterialTheme.colorScheme.primary
                            ) {
                                Text(
                                    text = compactCount(totalUnread),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSearching)
                                        MaterialTheme.colorScheme.onTertiary
                                    else
                                        MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }

                        // Overflow menu (rename / delete) — only shown when at least
                        // one callback is wired so existing callers stay unchanged.
                        if (onRename != null || onDelete != null) {
                            Box {
                                IconButton(
                                    onClick = { menuExpanded = true },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "Folder options",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                AppDropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false }
                                ) {
                                    if (onRename != null) {
                                        AppDropdownMenuItem(
                                            text = "Rename",
                                            icon = Icons.Outlined.DriveFileRenameOutline,
                                            accent = AppMenuAccent.Green,
                                            onClick = {
                                                menuExpanded = false
                                                onRename()
                                            }
                                        )
                                    }
                                    if (onDelete != null) {
                                        AppDropdownMenuItem(
                                            text = "Delete",
                                            icon = Icons.Default.Delete,
                                            isDestructive = true,
                                            onClick = {
                                                menuExpanded = false
                                                onDelete()
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        if (tapBehavior == FolderTapBehavior.CHEVRON_ONLY) {
                            IconButton(onClick = onFolderClick) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = if (isExpanded) "Collapse" else "Expand",
                                    modifier = Modifier.rotate(chevronRotation),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = if (isExpanded) "Collapse" else "Expand",
                                modifier = Modifier.rotate(chevronRotation),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                colors = ListItemDefaults.colors(
                    containerColor = Color.Transparent,
                    headlineColor = if (isSelected)
                        MaterialTheme.colorScheme.onPrimaryContainer
                    else
                        MaterialTheme.colorScheme.onSurface
                )
            )
        }

        // Show feeds in folder when expanded with animation
        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically(animationSpec = tween(300)) + fadeIn(animationSpec = tween(300)),
            exit = shrinkVertically(animationSpec = tween(300)) + fadeOut(animationSpec = tween(200))
        ) {
            Column(
                modifier = Modifier.padding(top = 8.dp, start = 24.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                feedsInFolder.forEachIndexed { index, feed ->
                    val feedPosition = when {
                        feedsInFolder.size == 1 -> ListGroupPosition.Single
                        index == 0 -> ListGroupPosition.Top
                        index == feedsInFolder.lastIndex -> ListGroupPosition.Bottom
                        else -> ListGroupPosition.Middle
                    }
                    NewsFeedItem(
                        feed = feed,
                        isSelected = selectedFeed?.id == feed.id,
                        onClick = { onFeedClick(feed) },
                        searchResultCount = if (isSearching) searchResultCountByFeed[feed.id] ?: 0 else null,
                        position = feedPosition,
                        onRename = onFeedRename?.let { cb -> { cb(feed) } },
                        onMove = onFeedMove?.let { cb -> { cb(feed) } },
                        onDelete = onFeedDelete?.let { cb -> { cb(feed) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedFavicon(
    faviconLink: String?,
    isSelected: Boolean,
    size: Int
) {
    val iconTint = if (isSelected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.primary
    }

    if (!faviconLink.isNullOrBlank()) {
        SubcomposeAsyncImage(
            model = faviconLink,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(size.dp)
                .clip(RoundedCornerShape(4.dp)),
            loading = {
                RssFeedIcon(tint = iconTint, size = size)
            },
            error = {
                RssFeedIcon(tint = iconTint, size = size)
            },
            success = {
                SubcomposeAsyncImageContent()
            }
        )
    } else {
        RssFeedIcon(tint = iconTint, size = size)
    }
}

@Composable
private fun RssFeedIcon(
    tint: androidx.compose.ui.graphics.Color,
    size: Int
) {
    Icon(
        imageVector = Icons.Default.RssFeed,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(size.dp)
    )
}

/** Picked tile (shape + colour pair) for one folder avatar. */
private data class FolderTile(
    val shape: androidx.compose.ui.graphics.Shape,
    val container: androidx.compose.ui.graphics.Color,
    val onContainer: androidx.compose.ui.graphics.Color
)

/**
 * Single, consistent tile (shape + colour) for every folder. The mosaic
 * variant felt too playful — uniform avatars give the list a calmer,
 * library-feel hierarchy. We keep the M3 Expressive `Cookie4Sided` shape
 * (rounded-square with gentle 4-sided cookie curves) and `secondaryContainer`
 * for a soft, brand-tinted disk that works across themes.
 */
@Composable
private fun rememberFolderTile(folderId: Long): FolderTile {
    val cs = MaterialTheme.colorScheme
    return FolderTile(
        shape = cookieLikeShape,
        container = cs.secondaryContainer,
        onContainer = cs.onSecondaryContainer
    )
}

/**
 * Asymmetric rounded shape that approximates the M3 Expressive
 * `Cookie4Sided` cookie. Used in `commonMain` so the cookie look ships to
 * every target — including iOS, where the experimental `MaterialShapes`
 * APIs from material3 1.11-alpha aren't published with the new uikit
 * klibs. The visual is ~90% of the real cookie at the small avatar sizes
 * we use here.
 */
private val cookieLikeShape: Shape = RoundedCornerShape(
    topStart = CornerSize(18.dp),
    topEnd = CornerSize(14.dp),
    bottomEnd = CornerSize(18.dp),
    bottomStart = CornerSize(14.dp)
)
