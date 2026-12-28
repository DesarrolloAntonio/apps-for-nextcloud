package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.PreviewData
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.TripbookUiState
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.positionOf
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPane
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPaneBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppSearchField
import com.desarrollodroide.nextcloudapps.feature.ui.components.EmptyContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.PullToRefresh
import com.desarrollodroide.nextcloudapps.feature.ui.components.SidebarItem
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.tripbook.named
import com.desarrollodroide.nextcloudapps.tripbook.R

/** All the collections, one under the other: there can be a hundred of them. */
@Composable
fun CollectionsContent(
    state: TripbookUiState,
    onCollectionClick: (String) -> Unit,
    onNewCollection: () -> Unit,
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
                actions = { PendingButton(state, onRefresh) }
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
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = room.calculateTopPadding() + 8.dp,
                    bottom = room.calculateBottomPadding() + bottomPadding + 16.dp
                ),
                modifier = Modifier.fillMaxSize().testTag("tb_collections")
            ) {
                if (shown.isEmpty()) {
                    item("empty") {
                        when {
                            all.isEmpty() && state.isLoading -> Box(Modifier.fillParentMaxSize(), Alignment.Center) {
                                CircularProgressIndicator()
                            }
                            all.isEmpty() -> EmptyContent(
                                icon = Icons.Outlined.Folder,
                                title = stringResource(R.string.tripbook_no_collections),
                                subtitle = stringResource(R.string.tripbook_no_collections_hint),
                                actionText = stringResource(R.string.tripbook_new_collection),
                                actionIcon = Icons.Filled.Add,
                                onAction = onNewCollection,
                                modifier = Modifier.padding(top = 48.dp)
                            )
                            else -> EmptyContent(
                                icon = Icons.Filled.SearchOff,
                                title = stringResource(R.string.tripbook_nothing_matches),
                                subtitle = stringResource(R.string.tripbook_no_collection_found, query.trim()),
                                modifier = Modifier.padding(top = 48.dp)
                            )
                        }
                    }
                }
                itemsIndexed(shown, key = { _, item -> item.id }) { index, item ->
                    SidebarItem(
                        icon = Icons.Outlined.Folder,
                        label = item.collection.name,
                        selected = false,
                        onClick = { onCollectionClick(item.id) },
                        position = positionOf(index, shown.size),
                        count = item.placeCount,
                        modifier = Modifier.testTag("tb_collection_${item.id}")
                    )
                }
            }
        }
    }
}

@ThemePreviews
@Composable
private fun CollectionsContentPreview() = AppTheme {
    CollectionsContent(PreviewData.state, onCollectionClick = {}, onNewCollection = {}, onRefresh = {}, onBackClick = {})
}
