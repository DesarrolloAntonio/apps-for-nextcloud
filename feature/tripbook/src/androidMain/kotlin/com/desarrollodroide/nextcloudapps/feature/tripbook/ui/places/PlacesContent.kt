package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.AttentionBanner
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.PreviewData
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.placeCountText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.TripbookUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuDivider
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuSelectableItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPaneBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppSearchField
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.EmptyContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.ErrorContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.StayAtTop
import com.desarrollodroide.nextcloudapps.feature.ui.components.SyncIconButton
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCollection
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceFilter
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceSort
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceStatus
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What can be done in the list of places. */
data class PlacesActions(
    val onPlaceClick: (String) -> Unit,
    val onNewPlace: () -> Unit,
    val onQueryChange: (String) -> Unit,
    val onStatusChange: (PlaceStatus?) -> Unit,
    val onSortChange: (PlaceSort) -> Unit,
    val onAscendingChange: (Boolean) -> Unit,
    val onFiltersClick: () -> Unit,
    val onSettingsClick: () -> Unit,
    val onClearFilter: () -> Unit,
    val onRefresh: () -> Unit,
    val onAttentionClick: () -> Unit,
    val onSeeOnMap: () -> Unit,
    val onEditPlace: (String) -> Unit,
    val onVisitedChange: (placeId: String, isVisited: Boolean) -> Unit,
    val onChooseCollections: (String) -> Unit,
    val onShowOnMap: (String) -> Unit,
    val onDeletePlace: (String) -> Unit,
    val onEditCollection: (PlaceCollection) -> Unit,
    val onDeleteCollection: (PlaceCollection) -> Unit,
)

/** The places: all of them, or the ones of the collection that is open. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlacesContent(
    state: TripbookUiState,
    actions: PlacesActions,
    /** Null where there is nowhere to go back to: on a tablet the arrow is in the sidebar. */
    onBackClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** The one open beside the list, on a tablet. */
    selectedPlaceId: String? = null,
    /** On a tablet the sidebar has them. */
    showChips: Boolean = true,
    bottomPadding: Dp = 0.dp,
) {
    val blur = rememberBackdropBlurState()
    val gridState = rememberLazyGridState()
    val filter = state.filter
    val collection = state.openCollection

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            BackdropBlurTopBar(state = blur) {
                AppPaneBar(
                    title = collection?.collection?.name ?: stringResource(R.string.tripbook_places),
                    subtitle = collection?.let { placeCountText(it.placeCount) },
                    onBackClick = onBackClick,
                    actions = {
                        PendingButton(state, actions.onRefresh)
                        TopBarButton(
                            icon = Icons.Filled.Tune,
                            contentDescription = stringResource(R.string.tripbook_filters),
                            onClick = actions.onFiltersClick,
                            count = filter.hiddenCount,
                            modifier = Modifier.testTag("tb_filters")
                        )
                        SortButton(filter, actions)
                        if (collection != null) {
                            CollectionMenu(
                                onSeeOnMap = actions.onSeeOnMap,
                                onEdit = { actions.onEditCollection(collection.collection) },
                                onDelete = { actions.onDeleteCollection(collection.collection) }
                            )
                        } else {
                            TopBarButton(
                                icon = Icons.Outlined.Settings,
                                contentDescription = stringResource(R.string.tripbook_settings),
                                onClick = actions.onSettingsClick,
                                modifier = Modifier.testTag("tb_settings")
                            )
                        }
                    }
                ) {
                    AppSearchField(
                        value = filter.query,
                        onValueChange = actions.onQueryChange,
                        placeholder = stringResource(R.string.tripbook_search_places),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).testTag("tb_search")
                    )
                    if (showChips && collection == null) PlaceChips(state, actions)
                }
            }
        }
    ) { padding ->
        val pullState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = actions.onRefresh,
            state = pullState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = state.isRefreshing,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = padding.calculateTopPadding())
                )
            },
            modifier = Modifier.fillMaxSize().backdropBlurSource(blur)
        ) {
            val error = state.error
            when {
                state.library.places.isEmpty() && state.isLoading ->
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.library.places.isEmpty() && error != null ->
                    ErrorContent(error.asString(), actions.onRefresh, Modifier.padding(padding))
                else -> {
                    StayAtTop(gridState, state.places.firstOrNull()?.id)
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 156.dp),
                        state = gridState,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = padding.calculateTopPadding() + 8.dp,
                            bottom = padding.calculateBottomPadding() + bottomPadding + 16.dp
                        ),
                        modifier = Modifier.fillMaxSize().testTag("tb_places")
                    ) {
                        header(state, actions)
                        items(state.places, key = { it.id }, contentType = { "place" }) { item ->
                            PlaceCard(
                                item = item,
                                images = state.images,
                                onClick = { actions.onPlaceClick(item.id) },
                                isSelected = item.id == selectedPlaceId,
                                menu = { PlaceCardMenu(item, actions) },
                                modifier = Modifier.testTag("tb_place_${item.id}").animateItem()
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun LazyGridScope.header(state: TripbookUiState, actions: PlacesActions) {
    fun wide(key: String, content: @Composable () -> Unit) =
        item(key = key, span = { GridItemSpan(maxLineSpan) }, contentType = key) { content() }

    if (state.attention.isNotEmpty()) {
        wide("attention") {
            AttentionBanner(state.attention.size, actions.onAttentionClick)
        }
    }
    val description = state.openCollection?.collection?.description?.trim().orEmpty()
    // What is being looked for goes first.
    if (description.isNotEmpty() && state.filter.query.isBlank()) {
        wide("description") { CollectionDescription(description) }
    }
    if (!state.filter.isActive && state.nextAdventures.isNotEmpty()) {
        wide("next") {
            NextAdventuresCard(
                places = state.nextAdventures,
                plannedCount = state.library.plannedCount,
                images = state.images,
                onPlaceClick = actions.onPlaceClick
            )
        }
    }
    if (state.places.isEmpty()) {
        wide("empty") {
            if (state.library.places.isEmpty()) {
                EmptyContent(
                    icon = Icons.Filled.Luggage,
                    title = stringResource(R.string.tripbook_no_places),
                    subtitle = stringResource(R.string.tripbook_no_places_hint),
                    actionText = stringResource(R.string.tripbook_new_place),
                    actionIcon = Icons.Filled.Add,
                    onAction = actions.onNewPlace,
                    modifier = Modifier.padding(top = 48.dp)
                )
            } else if (state.openCollection?.placeCount == 0) {
                EmptyContent(
                    icon = Icons.Outlined.Folder,
                    title = stringResource(R.string.tripbook_collection_empty),
                    subtitle = stringResource(R.string.tripbook_collection_empty_hint),
                    modifier = Modifier.padding(top = 48.dp)
                )
            } else {
                EmptyContent(
                    icon = Icons.Filled.SearchOff,
                    title = stringResource(R.string.tripbook_nothing_matches),
                    subtitle = stringResource(R.string.tripbook_nothing_matches_hint),
                    actionText = stringResource(R.string.tripbook_clear_filters),
                    onAction = actions.onClearFilter,
                    modifier = Modifier.padding(top = 48.dp)
                )
            }
        }
    }
}

/** Only while there is something that is not on the server. */
@Composable
fun PendingButton(state: TripbookUiState, onClick: () -> Unit) {
    if (state.pendingCount == 0) return
    SyncIconButton(
        isSyncing = state.isRefreshing,
        onClick = onClick,
        icon = Icons.Filled.Sync,
        contentDescription = stringResource(UiR.string.common_sync_pending_changes),
        count = state.pendingCount
    )
}

@Composable
private fun SortButton(filter: PlaceFilter, actions: PlacesActions) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        TopBarButton(
            Icons.AutoMirrored.Filled.Sort,
            stringResource(UiR.string.common_sort),
            onClick = { isOpen = true },
            modifier = Modifier.testTag("tb_sort")
        )
        AppDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            PlaceSort.entries.forEach { option ->
                AppDropdownMenuSelectableItem(
                    text = stringResource(option.label),
                    selected = option == filter.sort,
                    onClick = {
                        isOpen = false
                        actions.onSortChange(option)
                    },
                    modifier = Modifier.testTag("tb_sort_${option.name.lowercase()}")
                )
            }
            AppDropdownMenuDivider()
            listOf(true, false).forEach { isAscending ->
                AppDropdownMenuSelectableItem(
                    text = stringResource(if (isAscending) UiR.string.common_ascending else UiR.string.common_descending),
                    selected = isAscending == filter.isAscending,
                    onClick = {
                        isOpen = false
                        actions.onAscendingChange(isAscending)
                    },
                    modifier = Modifier.testTag(if (isAscending) "tb_sort_ascending" else "tb_sort_descending")
                )
            }
        }
    }
}

private val PlaceSort.label: Int
    get() = when (this) {
        PlaceSort.NAME -> R.string.tripbook_sort_name
        PlaceSort.UPDATED -> UiR.string.common_last_modified
        PlaceSort.RATING -> R.string.tripbook_rating
        PlaceSort.DRIVE_TIME -> R.string.tripbook_sort_drive_time
    }

@Composable
private fun PlaceChips(state: TripbookUiState, actions: PlacesActions) {
    val filter = state.filter
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        val isAll = filter.status == null
        AppChip(
            text = stringResource(R.string.tripbook_all_count, state.library.places.size),
            selected = isAll,
            onClick = { actions.onStatusChange(null) },
            modifier = Modifier.testTag("tb_chip_all")
        )
        AppChip(
            text = stringResource(R.string.tripbook_planned_count, state.library.plannedCount),
            selected = filter.status == PlaceStatus.PLANNED,
            onClick = { actions.onStatusChange(PlaceStatus.PLANNED.takeIf { filter.status != it }) },
            modifier = Modifier.testTag("tb_chip_planned")
        )
        AppChip(
            text = stringResource(R.string.tripbook_visited_count, state.library.visitedCount),
            selected = filter.status == PlaceStatus.VISITED,
            onClick = { actions.onStatusChange(PlaceStatus.VISITED.takeIf { filter.status != it }) },
            modifier = Modifier.testTag("tb_chip_visited")
        )
    }
}

/** A chip with the tick of the other modules when it is chosen, and its own icon when it is not. */
@Composable
fun AppChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val shown = if (selected) Icons.Filled.Check else icon
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text) },
        leadingIcon = shown?.let { { Icon(it, contentDescription = null, modifier = Modifier.size(18.dp)) } },
        // Not see-through: under the bar go the photos of the list.
        colors = FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
    )
}

private val previewActions = PlacesActions(
    onPlaceClick = {}, onNewPlace = {}, onQueryChange = {}, onStatusChange = {}, onSeeOnMap = {},
    onSortChange = {}, onAscendingChange = {}, onFiltersClick = {}, onSettingsClick = {}, onClearFilter = {}, onRefresh = {},
    onAttentionClick = {},
    onEditPlace = {}, onVisitedChange = { _, _ -> }, onChooseCollections = {}, onShowOnMap = {}, onDeletePlace = {},
    onEditCollection = {}, onDeleteCollection = {}
)

@ThemePreviews
@Composable
private fun PlacesContentPreview() = AppTheme { PlacesContent(PreviewData.state, previewActions, onBackClick = {}) }

@ThemePreviews
@Composable
private fun PlacesContentEmptyPreview() = AppTheme {
    PlacesContent(TripbookUiState(isLoading = false, isRead = true), previewActions, onBackClick = {})
}
