package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.trips

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.areaOnMap
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.cluster
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.lines
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.dateRangeText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.dayAccent
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map.MapCredit
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map.MapLine
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.MapPadding
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map.TripbookMap
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map.pinColors
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map.rememberTripbookMapState
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDetails
import kotlin.math.floor

/** All these trips on one map, each with its colour. One that is only planned goes in dashes. */
@Composable
fun TripsMapContent(
    trips: List<TripDetails>,
    onTripClick: (String) -> Unit,
    /** What the bars cover. */
    covered: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val state = rememberTripbookMapState()
    val shown = remember(trips) { trips.filter { trip -> trip.stops.any { it.position != null } } }
    val points = remember(shown) { shown.flatMap { it.areaOnMap() } }
    // More than one where they start from the same place, which is usually home.
    var selectedIds by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val selected = shown.filter { it.trip.id in selectedIds }
    val around = MapPadding(
        left = SIDE, top = covered.calculateTopPadding().value + SIDE,
        right = SIDE, bottom = covered.calculateBottomPadding().value + SIDE
    )
    LaunchedEffect(points) { state.fit(points, around, animate = state.camera != null) }
    LaunchedEffect(around) { state.keepShown(around) }

    val inks = ExpressiveAccent.entries.associateWith { it.pinColors() }
    val lines = remember(shown, inks) {
        shown.flatMapIndexed { index, trip ->
            val color = inks.getValue(dayAccent(index + 1)).container
            trip.lines().map { MapLine(it.points, color, dashed = trip.figures.photos == 0) }
        }
    }
    val zoom by remember { derivedStateOf { floor((state.camera?.zoom ?: 0.0) * 2) / 2 } }
    val groups = remember(shown, zoom) {
        cluster(shown, zoom, PIN_RADIUS) { trip -> trip.stops.firstNotNullOf { it.position } }
    }
    Box(modifier.fillMaxSize()) {
        TripbookMap(
            state, Modifier.fillMaxSize().testTag("tb_trips_map"), lines, onClick = { selectedIds = emptyList() }
        ) {
            groups.forEach { group ->
                val first = group.items.first()
                val colors = inks.getValue(dayAccent(shown.indexOf(first) + 1))
                val isSelected = first.trip.id in selectedIds
                val names = group.items.joinToString { it.trip.name }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .zIndex(if (isSelected) 1f else 0f)
                        .at(group.center, Alignment.Center)
                        .size(if (isSelected) 48.dp else 40.dp)
                        .background(colors.container, CircleShape)
                        .border(2.dp, colors.onContainer, CircleShape)
                        .clickable(role = Role.Button) { selectedIds = group.items.map { it.trip.id } }
                        .semantics { contentDescription = names }
                ) {
                    if (group.items.size == 1) {
                        Icon(
                            Icons.Filled.Luggage, contentDescription = null,
                            tint = colors.onContainer, modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Text(
                            "${group.items.size}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.onContainer,
                            modifier = Modifier.clearAndSetSemantics { }
                        )
                    }
                }
            }
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(start = 12.dp, end = 12.dp, bottom = covered.calculateBottomPadding() + 8.dp)
        ) {
            if (selected.isNotEmpty()) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.heightIn(max = 300.dp)) {
                    items(selected, key = { it.trip.id }) { SelectedTripCard(it) { onTripClick(it.trip.id) } }
                }
            }
            MapCredit()
        }
    }
}

@Composable
private fun SelectedTripCard(trip: TripDetails, onClick: () -> Unit) = Surface(
    onClick = onClick,
    shape = RoundedCornerShape(24.dp),
    color = MaterialTheme.colorScheme.surface,
    shadowElevation = 4.dp,
    modifier = Modifier.fillMaxWidth().testTag("tb_trips_map_card")
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
        Column(Modifier.weight(1f)) {
            Text(
                trip.trip.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val details = listOfNotNull(dateRangeText(trip.firstDate, trip.lastDate), tripFiguresText(trip.figures))
            Text(
                details.joinToString("\n"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
    }
}

private const val SIDE = 48.0

/** Nearer than this, one would be on top of the other. */
private const val PIN_RADIUS = 36.0
