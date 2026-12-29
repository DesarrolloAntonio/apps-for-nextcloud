package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.PlaceImage
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.PreviewData
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.placeCountText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.style
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.ImageAccess
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.TripbookUiState
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.positionOf
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPane
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPaneBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppSearchField
import com.desarrollodroide.nextcloudapps.feature.ui.components.EmptyContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.PullToRefresh
import com.desarrollodroide.nextcloudapps.feature.ui.components.SidebarItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.tripbook.CollectionItem
import com.desarrollodroide.nextcloudapps.model.tripbook.named
import com.desarrollodroide.nextcloudapps.tripbook.R

/** All the collections, there can be a hundred of them: one under the other, or with a photo in as many columns as fit. */
@Composable
fun CollectionsContent(
    state: TripbookUiState,
    onCollectionClick: (String) -> Unit,
    onNewCollection: () -> Unit,
    onGridChange: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    /** Null where there is nowhere to go back to: on a tablet the arrow is in the sidebar. */
    onBackClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val all = state.library.collections
    val shown = remember(all, query) { all.named(query) }

    AppPane(
        modifier = modifier,
        isUnderSystemBar = true,
        bar = {
            AppPaneBar(
                title = stringResource(R.string.tripbook_collections),
                onBackClick = onBackClick,
                actions = {
                    PendingButton(state, onRefresh)
                    if (all.isNotEmpty()) ViewButton(state.areCollectionsInGrid, onGridChange)
                }
            ) {
                if (all.isNotEmpty()) {
                    AppSearchField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = stringResource(R.string.tripbook_search_collections),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).testTag("tb_collections_search")
                    )
                }
            }
        }
    ) { room ->
        PullToRefresh(state.isRefreshing, onRefresh, room) {
            if (all.isEmpty() && state.isLoading) {
                CircularProgressIndicator(Modifier.fillMaxSize().wrapContentSize())
                return@PullToRefresh
            }
            val isGrid = state.areCollectionsInGrid
            LazyVerticalGrid(
                columns = if (isGrid) GridCells.Adaptive(minSize = 156.dp) else GridCells.Fixed(1),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(if (isGrid) 12.dp else 3.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = room.calculateTopPadding() + 8.dp,
                    bottom = room.calculateBottomPadding() + bottomPadding + 16.dp
                ),
                modifier = Modifier.fillMaxSize().testTag("tb_collections")
            ) {
                if (shown.isEmpty()) {
                    item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        if (all.isEmpty()) {
                            EmptyContent(
                                icon = Icons.Outlined.Folder,
                                title = stringResource(R.string.tripbook_no_collections),
                                subtitle = stringResource(R.string.tripbook_no_collections_hint),
                                actionText = stringResource(R.string.tripbook_new_collection),
                                actionIcon = Icons.Filled.Add,
                                onAction = onNewCollection,
                                modifier = Modifier.padding(top = 48.dp)
                            )
                        } else {
                            EmptyContent(
                                icon = Icons.Filled.SearchOff,
                                title = stringResource(R.string.tripbook_nothing_matches),
                                subtitle = stringResource(R.string.tripbook_no_collection_found, query.trim()),
                                modifier = Modifier.padding(top = 48.dp)
                            )
                        }
                    }
                }
                itemsIndexed(shown, key = { _, item -> item.id }, contentType = { _, _ -> isGrid }) { index, item ->
                    val tagged = Modifier.testTag("tb_collection_${item.id}")
                    if (isGrid) {
                        CollectionCard(item, state.images, onClick = { onCollectionClick(item.id) }, tagged)
                    } else {
                        SidebarItem(
                            icon = Icons.Outlined.Folder,
                            label = item.collection.name,
                            selected = false,
                            onClick = { onCollectionClick(item.id) },
                            position = positionOf(index, shown.size),
                            count = item.placeCount,
                            modifier = tagged
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewButton(isGrid: Boolean, onChange: (Boolean) -> Unit) = TopBarButton(
    icon = if (isGrid) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView,
    contentDescription = stringResource(if (isGrid) R.string.tripbook_see_as_list else R.string.tripbook_see_as_grid),
    onClick = { onChange(!isGrid) },
    modifier = Modifier.testTag("tb_collections_view")
)

/** As the card of a place, with the photo of one of its places. */
@Composable
private fun CollectionCard(item: CollectionItem, images: ImageAccess?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(Modifier.fillMaxWidth()) {
            val picture = Modifier.fillMaxWidth().height(116.dp)
            val cover = item.coverPlace
            if (cover != null) {
                PlaceImage(cover.cover, images, cover.category.style, picture)
            } else {
                Box(picture.background(MaterialTheme.colorScheme.secondaryContainer), Alignment.Center) {
                    Icon(
                        Icons.Outlined.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(40.dp)
                    )
                }
            }
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                // Always as tall as two lines, so that the cards of a row are the same height.
                Text(
                    item.collection.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    placeCountText(item.placeCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@ThemePreviews
@Composable
private fun CollectionsContentPreview() = AppTheme {
    CollectionsContent(
        PreviewData.state, onCollectionClick = {}, onNewCollection = {}, onGridChange = {}, onRefresh = {}, onBackClick = {}
    )
}

@ThemePreviews
@Composable
private fun CollectionsGridPreview() = AppTheme {
    CollectionsContent(
        PreviewData.state.copy(areCollectionsInGrid = true),
        onCollectionClick = {}, onNewCollection = {}, onGridChange = {}, onRefresh = {}, onBackClick = {}
    )
}
