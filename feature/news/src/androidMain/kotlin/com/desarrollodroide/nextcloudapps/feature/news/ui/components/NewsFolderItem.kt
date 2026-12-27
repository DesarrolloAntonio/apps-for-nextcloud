package com.desarrollodroide.nextcloudapps.feature.news.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.FolderTapBehavior
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.ListGroupPosition
import com.desarrollodroide.nextcloudapps.feature.ui.components.connectedListItemShape
import com.desarrollodroide.nextcloudapps.news.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * A folder in the sidebar and, when it is unfolded, its feeds.
 *
 * @param feedCount null while it is not known yet: on the first sync the folders arrive before their feeds, and it
 *   would say "0 feeds".
 * @param isResultCount [count] is what a search has found, and not what there is to read.
 * @param tapBehavior the "Expand folder by tapping" setting: with the whole row, a tap folds it and holding it opens
 *   it; with the arrow only, a tap opens it.
 * @param onOpen to see all its articles together.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NewsFolderItem(
    name: String,
    feedCount: Int?,
    count: Int,
    isResultCount: Boolean,
    isSelected: Boolean,
    isExpanded: Boolean,
    tapBehavior: FolderTapBehavior,
    position: ListGroupPosition,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    feeds: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val isWholeRow = tapBehavior == FolderTapBehavior.ENTIRE_ROW
    Column(modifier = modifier) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = if (isWholeRow) onToggle else onOpen,
                    onLongClick = onOpen.takeIf { isWholeRow },
                    onLongClickLabel = stringResource(UiR.string.common_open_folder)
                ),
            shape = connectedListItemShape(position),
            color = if (isSelected) colors.primaryContainer else colors.surfaceContainer
        ) {
            ListItem(
                leadingContent = { FolderTile() },
                headlineContent = {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                supportingContent = { FeedCount(feedCount) },
                trailingContent = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        CountPill(count, isResultCount, padding = PaddingValues(horizontal = 12.dp, vertical = 6.dp))
                        FolderMenu(onRename, onDelete)
                        FolderArrow(isExpanded, onClick = onToggle.takeIf { !isWholeRow })
                    }
                },
                colors = ListItemDefaults.colors(
                    containerColor = Color.Transparent,
                    headlineColor = if (isSelected) colors.onPrimaryContainer else colors.onSurface
                )
            )
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically(animationSpec = tween(300)) + fadeIn(animationSpec = tween(300)),
            exit = shrinkVertically(animationSpec = tween(300)) + fadeOut(animationSpec = tween(200))
        ) {
            Column(
                modifier = Modifier.padding(top = 8.dp, start = 24.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) { feeds() }
        }
    }
}

/** The same shape and color for every folder: with uniform avatars the list stays calm. */
@Composable
private fun FolderTile() {
    Surface(
        modifier = Modifier.size(48.dp),
        shape = cookieLikeShape,
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Default.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun FeedCount(count: Int?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Default.RssFeed,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = if (count == null) {
                stringResource(R.string.news_syncing)
            } else {
                pluralStringResource(R.plurals.news_feed_count, count, count)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun FolderMenu(onRename: () -> Unit, onDelete: () -> Unit) {
    RowMenu(contentDescription = stringResource(R.string.news_folder_options)) { close ->
        RenameMenuItem(onClick = { close(); onRename() })
        AppDropdownMenuItem(
            text = stringResource(UiR.string.common_delete),
            icon = Icons.Default.Delete,
            isDestructive = true,
            onClick = { close(); onDelete() }
        )
    }
}

/** @param onClick null when it is the whole row that folds the folder: then the arrow only tells how it is. */
@Composable
private fun FolderArrow(isExpanded: Boolean, onClick: (() -> Unit)?) {
    val rotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = tween(durationMillis = 300),
        label = "folderArrow"
    )
    val arrow = @Composable {
        Icon(
            imageVector = Icons.Default.KeyboardArrowDown,
            contentDescription = stringResource(
                if (isExpanded) UiR.string.common_collapse else UiR.string.common_expand
            ),
            modifier = Modifier.rotate(rotation),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    if (onClick != null) IconButton(onClick = onClick) { arrow() } else arrow()
}
