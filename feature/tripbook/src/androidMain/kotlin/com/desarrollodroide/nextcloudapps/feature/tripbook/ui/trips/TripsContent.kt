package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.trips

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.AttentionBanner
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.PreviewData
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.TripbookUiState
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.AppChip
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.PendingButton
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppPaneBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppSearchField
import com.desarrollodroide.nextcloudapps.feature.ui.components.BackdropBlurTopBar
import com.desarrollodroide.nextcloudapps.feature.ui.components.EmptyContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.ErrorContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.StayAtTop
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.components.backdropBlurSource
import com.desarrollodroide.nextcloudapps.feature.ui.components.rememberBackdropBlurState
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.tripbook.TripFilter
import com.desarrollodroide.nextcloudapps.tripbook.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripsContent(
    state: TripbookUiState,
    onTripClick: (String) -> Unit,
    onNewTrip: () -> Unit,
    onFilterChange: (TripFilter) -> Unit,
    onQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onAttentionClick: () -> Unit,
    onBackClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp,
) {
    val blur = rememberBackdropBlurState()
    val gridState = rememberLazyGridState()
    var isSearching by rememberSaveable { mutableStateOf(false) }
    val stopSearching = {
        isSearching = false
        onQueryChange("")
    }
    BackHandler(enabled = isSearching, onBack = stopSearching)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            BackdropBlurTopBar(state = blur) {
                AppPaneBar(
                    title = stringResource(R.string.tripbook_trips),
                    onBackClick = onBackClick,
                    actions = {
                        PendingButton(state, onRefresh)
                        TopBarButton(
                            icon = if (isSearching) Icons.Filled.SearchOff else Icons.Filled.Search,
                            contentDescription = stringResource(R.string.tripbook_search_trips),
                            onClick = { if (isSearching) stopSearching() else isSearching = true },
                            modifier = Modifier.testTag("tb_trips_search")
                        )
                    }
                ) {
                    if (isSearching) {
                        AppSearchField(
                            value = state.tripQuery,
                            onValueChange = onQueryChange,
                            placeholder = stringResource(R.string.tripbook_search_trips),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                    TripChips(state, onFilterChange)
                }
            }
        }
    ) { padding ->
        val pullState = rememberPullToRefreshState()
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = onRefresh,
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
                state.allTrips.isEmpty() && state.isLoading ->
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                state.allTrips.isEmpty() && error != null ->
                    ErrorContent(error.asString(), onRefresh, Modifier.padding(padding))
                else -> {
                    StayAtTop(gridState, state.trips.firstOrNull()?.id)
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 320.dp),
                        state = gridState,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = padding.calculateTopPadding() + 8.dp,
                            bottom = padding.calculateBottomPadding() + bottomPadding + 16.dp
                        ),
                        modifier = Modifier.fillMaxSize().testTag("tb_trips")
                    ) {
                        if (state.attention.isNotEmpty()) {
                            item(key = "attention", span = { GridItemSpan(maxLineSpan) }) {
                                AttentionBanner(state.attention.size, onAttentionClick)
                            }
                        }
                        if (state.trips.isEmpty()) {
                            item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                                NoTrips(isFiltered = state.allTrips.isNotEmpty(), onNewTrip)
                            }
                        }
                        items(state.trips, key = { it.id }) { item ->
                            TripCard(
                                item, state.images, { onTripClick(item.id) },
                                Modifier.testTag("tb_trip_${item.id}").animateItem()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoTrips(isFiltered: Boolean, onNewTrip: () -> Unit) {
    val modifier = Modifier.padding(top = 48.dp)
    if (isFiltered) {
        EmptyContent(
            icon = Icons.Filled.SearchOff,
            title = stringResource(R.string.tripbook_nothing_matches),
            subtitle = stringResource(R.string.tripbook_no_trip_matches),
            modifier = modifier
        )
    } else {
        EmptyContent(
            icon = Icons.Filled.Luggage,
            title = stringResource(R.string.tripbook_no_trips),
            subtitle = stringResource(R.string.tripbook_no_trips_hint),
            actionText = stringResource(R.string.tripbook_new_trip),
            actionIcon = Icons.Filled.Add,
            onAction = onNewTrip,
            modifier = modifier
        )
    }
}

@Composable
private fun TripChips(state: TripbookUiState, onFilterChange: (TripFilter) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        TripFilter.entries.forEach { filter ->
            val text = when (filter) {
                TripFilter.ALL -> R.string.tripbook_all_count
                TripFilter.PLANNED -> R.string.tripbook_planned_count
                TripFilter.WITH_PHOTOS -> R.string.tripbook_with_photos_count
                TripFilter.SHARED -> R.string.tripbook_shared_count
            }
            AppChip(
                text = stringResource(text, state.tripCount(filter)),
                selected = state.tripFilter == filter,
                onClick = { onFilterChange(if (state.tripFilter == filter) TripFilter.ALL else filter) },
                modifier = Modifier.testTag("tb_trips_${filter.name.lowercase()}")
            )
        }
    }
}

@ThemePreviews
@Composable
private fun TripsContentPreview() = AppTheme {
    TripsContent(
        PreviewData.state, onTripClick = {}, onNewTrip = {}, onFilterChange = {}, onQueryChange = {}, onRefresh = {},
        onAttentionClick = {}, onBackClick = {}
    )
}
