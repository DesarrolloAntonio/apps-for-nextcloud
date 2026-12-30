package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.ElevatedFilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.MapPadding
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.cluster
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.PlaceImage
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.name
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.style
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.ImageAccess
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.TripbookUiState
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.AppChip
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.DriveTime
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.RatingLabel
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppSearchField
import com.desarrollodroide.nextcloudapps.feature.ui.components.FocusSink
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.model.tripbook.GeoPoint
import com.desarrollodroide.nextcloudapps.model.tripbook.Place
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceStatus
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlin.math.floor

/** The place on the map, or null if nobody has said where it is. */
val Place.point: GeoPoint?
    get() {
        val lat = latitude ?: return null
        val lon = longitude ?: return null
        return GeoPoint(lat, lon)
    }

/** The places that pass the filter, on the map. */
@Composable
fun PlacesMapContent(
    state: TripbookUiState,
    onPlaceClick: (String) -> Unit,
    onQueryChange: (String) -> Unit,
    onStatusChange: (PlaceStatus?) -> Unit,
    onFiltersClick: () -> Unit,
    /** The map can be of one collection: then it goes back to all the places. */
    onCloseCollection: () -> Unit,
    onBackClick: (() -> Unit)?,
    /** The place that was asked for is in view. */
    onPlaceShown: () -> Unit,
    modifier: Modifier = Modifier,
    /** What the bar at the bottom covers. */
    bottomPadding: Dp = 0.dp,
) {
    val mapState = rememberTripbookMapState()
    val places = remember(state.places) { state.places.filter { it.place.hasPosition } }
    val points = remember(places) { places.mapNotNull { it.place.point } }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = places.firstOrNull { it.id == selectedId }

    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val around = MapPadding(
        left = SIDE,
        top = insets.calculateTopPadding().value + TOP_CONTROLS,
        right = SIDE,
        bottom = insets.calculateBottomPadding().value + bottomPadding.value + SIDE
    )
    fun showAll(animate: Boolean) = mapState.fit(points, around, animate = animate)
    LaunchedEffect(around) { mapState.keepShown(around) }

    // The first time there is something to show, and each time the filter leaves other places.
    LaunchedEffect(places.map { it.id }.toSet()) {
        if (state.placeOnMap != null) return@LaunchedEffect
        if (mapState.camera == null || state.filter.isActive) showAll(animate = mapState.camera != null)
    }
    LaunchedEffect(state.placeOnMap, places) {
        val item = places.firstOrNull { it.id == state.placeOnMap } ?: return@LaunchedEffect
        selectedId = item.id
        mapState.fit(listOfNotNull(item.place.point), around, animate = mapState.camera != null)
        onPlaceShown()
    }

    Box(modifier.fillMaxSize()) {
        // In halves, as the clusters: otherwise they would be worked out again in every frame of a pinch.
        val zoom by remember { derivedStateOf { floor((mapState.camera?.zoom ?: 0.0) * 2) / 2 } }
        val clusters = remember(places, zoom) {
            cluster(places, zoom, CLUSTER_RADIUS) { it.place.point ?: GeoPoint(0.0, 0.0) }
        }
        TripbookMap(mapState, Modifier.fillMaxSize(), onClick = { selectedId = null }) {
            state.library.settings.home?.let { HomePin(Modifier.at(GeoPoint(it.lat, it.lon))) }
            clusters.forEach { group ->
                val item = group.single
                if (item != null) {
                    val point = item.place.point ?: return@forEach
                    val isSelected = item.id == selectedId
                    PlacePin(
                        name = item.place.name,
                        style = item.category.style,
                        isVisited = item.place.isVisited,
                        isSelected = isSelected,
                        onClick = { selectedId = item.id },
                        modifier = Modifier.zIndex(if (isSelected) 1f else 0f).at(point)
                    )
                } else {
                    ClusterPin(group.items.size, Modifier.at(group.center)) {
                        mapState.fit(group.items.mapNotNull { it.place.point }, around, maxZoom = NEAREST, animate = true)
                    }
                }
            }
        }

        Column(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(12.dp)) {
            FocusSink()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.widthIn(max = 640.dp)
            ) {
                if (onBackClick != null) {
                    TopBarButton(
                        Icons.AutoMirrored.Filled.ArrowBack, stringResource(UiR.string.common_back), onBackClick
                    )
                }
                AppSearchField(
                    value = state.filter.query,
                    onValueChange = onQueryChange,
                    placeholder = stringResource(R.string.tripbook_search_places),
                    modifier = Modifier.weight(1f)
                )
                TopBarButton(
                    Icons.Filled.Tune,
                    stringResource(R.string.tripbook_filters),
                    onFiltersClick,
                    count = state.filter.hiddenCount
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                val collection = state.openCollection
                if (collection != null) {
                    AppChip(
                        text = collection.collection.name,
                        selected = true,
                        onClick = onCloseCollection,
                        modifier = Modifier.testTag("tb_map_collection")
                    )
                } else {
                    StatusChip(PlaceStatus.PLANNED, state.filter.status, onStatusChange)
                    StatusChip(PlaceStatus.VISITED, state.filter.status, onStatusChange)
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(start = 12.dp, end = 12.dp, bottom = bottomPadding + 8.dp)
        ) {
            if (points.isNotEmpty()) {
                SmallFloatingActionButton(
                    onClick = { showAll(animate = true) },
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(48.dp).testTag("tb_map_all")
                ) { Icon(Icons.Filled.ZoomOutMap, stringResource(R.string.tripbook_show_all_places)) }
            }
            AnimatedVisibility(
                visible = selected != null,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 }
            ) {
                selected?.let { SelectedPlaceCard(it, state.images) { onPlaceClick(it.id) } }
            }
            MapCredit()
        }
    }
}

/** The key to the colours of the pins, which also shows or hides each kind. */
@Composable
private fun StatusChip(status: PlaceStatus, current: PlaceStatus?, onChange: (PlaceStatus?) -> Unit) {
    val isOn = current == null || current == status
    ElevatedFilterChip(
        selected = isOn,
        // Hiding the only kind that is shown would leave the map empty: it shows both again.
        onClick = {
            onChange(if (current == null) PlaceStatus.entries.first { it != status } else null)
        },
        label = {
            Text(
                stringResource(
                    if (status == PlaceStatus.PLANNED) R.string.tripbook_planned else R.string.tripbook_visited
                )
            )
        },
        leadingIcon = {
            Surface(
                color = pinColors(isVisited = status == PlaceStatus.VISITED).container,
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.size(12.dp)
            ) { }
        }
    )
}

@Composable
private fun SelectedPlaceCard(item: PlaceItem, images: ImageAccess?, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
        modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().testTag("tb_map_place")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(10.dp)
        ) {
            PlaceImage(
                item.cover, images, item.category.style, Modifier.size(104.dp, 92.dp).clip(RoundedCornerShape(20.dp))
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
                Text(
                    item.place.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    item.place.locationText?.takeIf { it.isNotBlank() } ?: item.category.name(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(20.dp)) {
                    DriveTime(item)
                    item.place.rating?.let { RatingLabel(it) }
                }
            }
        }
    }
}

private const val SIDE = 48.0
private const val TOP_CONTROLS = 140.0
private const val CLUSTER_RADIUS = 40.0
private const val NEAREST = 16.0
