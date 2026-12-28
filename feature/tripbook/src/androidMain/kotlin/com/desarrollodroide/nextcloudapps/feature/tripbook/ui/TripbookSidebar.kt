package com.desarrollodroide.nextcloudapps.feature.tripbook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.TripbookUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.ListGroupPosition
import com.desarrollodroide.nextcloudapps.feature.ui.components.SectionLabel
import com.desarrollodroide.nextcloudapps.feature.ui.components.SidebarItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceStatus
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** Where everything is, always in view on a tablet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripbookSidebar(
    state: TripbookUiState,
    section: TripbookSection,
    selectedTripId: String?,
    onSection: (TripbookSection) -> Unit,
    onTrip: (String) -> Unit,
    onStatus: (PlaceStatus?) -> Unit,
    onCollection: (String) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val filter = state.filter
    val isPlaces = section == TripbookSection.PLACES
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tripbook_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    TopBarButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(UiR.string.common_back), onBackClick)
                }
            )
        }
    ) { padding ->
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(3.dp),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp
            ),
            modifier = Modifier.fillMaxSize().testTag("tb_sidebar")
        ) {
            label("places_label", R.string.tripbook_places)
            item("all") {
                SidebarItem(
                    icon = Icons.Filled.Place,
                    label = stringResource(R.string.tripbook_all_places),
                    selected = isPlaces && filter.status == null,
                    onClick = { onStatus(null) },
                    position = ListGroupPosition.Top,
                    count = state.library.places.size
                )
            }
            item("planned") {
                SidebarItem(
                    icon = Icons.Filled.Bookmark,
                    label = stringResource(R.string.tripbook_planned),
                    selected = isPlaces && filter.status == PlaceStatus.PLANNED,
                    onClick = { onStatus(PlaceStatus.PLANNED) },
                    position = ListGroupPosition.Middle,
                    count = state.library.plannedCount
                )
            }
            item("visited") {
                SidebarItem(
                    icon = Icons.Filled.CheckCircle,
                    label = stringResource(R.string.tripbook_visited),
                    selected = isPlaces && filter.status == PlaceStatus.VISITED,
                    onClick = { onStatus(PlaceStatus.VISITED) },
                    position = ListGroupPosition.Middle,
                    count = state.library.visitedCount
                )
            }
            item("map") {
                SidebarItem(
                    icon = Icons.Filled.Map,
                    label = stringResource(R.string.tripbook_map),
                    selected = section == TripbookSection.MAP,
                    onClick = { onSection(TripbookSection.MAP) },
                    position = ListGroupPosition.Bottom
                )
            }
            label("trips_label", R.string.tripbook_trips)
            item("trips") {
                SidebarItem(
                    icon = Icons.Filled.Luggage,
                    label = stringResource(R.string.tripbook_all_trips),
                    selected = section == TripbookSection.TRIPS && selectedTripId == null,
                    onClick = { onSection(TripbookSection.TRIPS) },
                    position = positionOf(0, state.allTrips.size + 1),
                    count = state.allTrips.size
                )
            }
            itemsIndexed(state.allTrips, key = { _, trip -> trip.trip.id }) { index, trip ->
                SidebarItem(
                    icon = Icons.Filled.Route,
                    label = trip.trip.name,
                    selected = section == TripbookSection.TRIPS && selectedTripId == trip.trip.id,
                    onClick = { onTrip(trip.trip.id) },
                    position = positionOf(index + 1, state.allTrips.size + 1)
                )
            }
            val collections = state.library.collections
            val isCollections = section == TripbookSection.COLLECTIONS
            label("collections_label", R.string.tripbook_collections)
            item("collections") {
                SidebarItem(
                    icon = Icons.Filled.Folder,
                    label = stringResource(R.string.tripbook_all_collections),
                    selected = isCollections && filter.collectionId == null,
                    onClick = { onSection(TripbookSection.COLLECTIONS) },
                    position = positionOf(0, collections.size + 1),
                    count = collections.size
                )
            }
            itemsIndexed(collections, key = { _, item -> item.id }) { index, item ->
                SidebarItem(
                    icon = Icons.Outlined.Folder,
                    label = item.collection.name,
                    selected = isCollections && filter.collectionId == item.id,
                    onClick = { onCollection(item.id) },
                    position = positionOf(index + 1, collections.size + 1),
                    count = item.placeCount
                )
            }
        }
    }
}

private fun LazyListScope.label(key: String, text: Int) = item(key) { SectionLabel(stringResource(text)) }

fun positionOf(index: Int, size: Int): ListGroupPosition = when {
    size == 1 -> ListGroupPosition.Single
    index == 0 -> ListGroupPosition.Top
    index == size - 1 -> ListGroupPosition.Bottom
    else -> ListGroupPosition.Middle
}
