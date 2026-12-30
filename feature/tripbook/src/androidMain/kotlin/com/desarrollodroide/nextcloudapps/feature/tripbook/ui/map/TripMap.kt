package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.MapPadding
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.areaOnMap
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.cluster
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.lines
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.TripPhotoImage
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.dayAccent
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.title
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.ImageAccess
import com.desarrollodroide.nextcloudapps.feature.ui.components.AccentColors
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.colors
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDetails
import com.desarrollodroide.nextcloudapps.model.tripbook.TripStop
import com.desarrollodroide.nextcloudapps.tripbook.R
import kotlin.math.floor

/** The way of a trip and its stops, each day with its colour. */
@Composable
fun TripMap(
    trip: TripDetails,
    images: ImageAccess?,
    /** The day that is chosen, or null for all: the map goes to it, and shows nothing of the others. */
    day: Int?,
    padding: MapPadding,
    modifier: Modifier = Modifier,
    isInteractive: Boolean = true,
    onClick: (() -> Unit)? = null,
    onStopClick: ((TripStop) -> Unit)? = null,
) {
    val state = rememberTripbookMapState(trip.trip.id)
    val dayOf = remember(trip.days) { trip.days.flatMap { d -> d.stops.map { it.id to d.number } }.toMap() }
    val located = remember(trip.stops) { trip.stops.filter { it.position != null } }
    val shown = remember(located, day) { located.filter { day == null || dayOf[it.id] == day } }

    val area = remember(trip, day) { trip.areaOnMap(day) }
    LaunchedEffect(area) { state.fit(area, padding, animate = state.camera != null) }
    LaunchedEffect(padding) { state.keepShown(padding) }

    val inks = ExpressiveAccent.entries.associateWith { it.pinColors() }
    val lines = remember(trip, day, inks) {
        trip.lines(day).map { MapLine(it.points, inks.getValue(dayAccent(it.day)).container, dashed = it.isEstimate) }
    }

    val zoom by remember { derivedStateOf { floor((state.camera?.zoom ?: 0.0) * 2) / 2 } }
    val groups = remember(shown, zoom) { cluster(shown, zoom, PIN_RADIUS) { it.position!! } }
    TripbookMap(
        state = state,
        lines = lines,
        isInteractive = isInteractive,
        onClick = onClick?.let { { _ -> it() } },
        clickLabel = stringResource(R.string.tripbook_open_map),
        modifier = modifier.testTag("tb_trip_map")
    ) {
        // The first ones on top: they are the ones that give the way its direction.
        groups.forEachIndexed { index, group ->
            val first = group.items.first()
            StopPin(
                stop = first,
                label = numbersText(group.items.map { it.number }),
                colors = inks.getValue(dayAccent(dayOf[first.id] ?: 1)),
                images = images,
                onClick = when {
                    group.items.size > 1 && isInteractive -> {
                        { state.fit(group.items.mapNotNull { it.position }, padding, maxZoom = NEAREST, animate = true) }
                    }
                    onStopClick != null -> {
                        { onStopClick(first) }
                    }
                    else -> null
                },
                modifier = Modifier.zIndex((groups.size - index).toFloat()).at(
                    // The one with a photo points at its place; the number alone is on it.
                    group.center, if (first.photos.isEmpty()) Alignment.Center else Alignment.BottomCenter
                )
            )
        }
    }
}

/** `1`, `1–3` or `1, 4`: the stops that are in the same pin. */
private fun numbersText(numbers: List<Int>): String {
    val sorted = numbers.sorted()
    val isRun = sorted.size > 1 && sorted.last() - sorted.first() == sorted.size - 1
    return when {
        isRun -> "${sorted.first()}–${sorted.last()}"
        sorted.size > MAX_NUMBERS -> "${sorted.first()}…"
        else -> sorted.joinToString(", ")
    }
}

/** The dark one of the pair in both themes: over a map a light pin is lost. */
@Composable
internal fun ExpressiveAccent.pinColors(): AccentColors {
    val pair = colors()
    val isDarkInk = pair.onContainer.luminance() < pair.container.luminance()
    val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return if (isDarkInk != isDarkTheme) AccentColors(pair.onContainer, pair.container) else pair
}

/** The photo of the stop, with its number and a point that says where. */
@Composable
private fun StopPin(
    stop: TripStop,
    label: String,
    colors: AccentColors,
    images: ImageAccess?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val spoken = stringResource(R.string.tripbook_stop_named, label, stop.title())
    val shape = RoundedCornerShape(14.dp)
    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier
            .size(width = 56.dp, height = STOP_PIN_HEIGHT)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = spoken }
    ) {
        val photo = stop.photos.firstOrNull()
        if (photo != null) {
            // The point under the photo, as a square turned around.
            Box(
                Modifier.align(Alignment.BottomCenter).offset(y = (-4).dp).size(12.dp)
                    .background(colors.container, androidx.compose.foundation.shape.CutCornerShape(6.dp))
            )
            TripPhotoImage(
                photo, images, contentDescription = null,
                modifier = Modifier.padding(top = 8.dp).size(40.dp).shadow(3.dp, shape).border(3.dp, colors.container, shape)
                    .padding(2.dp).clip(RoundedCornerShape(12.dp))
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(if (photo != null) Alignment.TopStart else Alignment.Center)
                .heightIn(min = if (photo != null) 24.dp else 32.dp)
                .widthIn(min = if (photo != null) 24.dp else 32.dp)
                .background(colors.container, CircleShape)
                .border(2.dp, colors.onContainer, CircleShape)
                .padding(horizontal = 6.dp)
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = colors.onContainer,
                maxLines = 1
            )
        }
    }
}

private const val PIN_RADIUS = 34.0

/** All of it is over the place of the stop, if it has a photo. */
internal val STOP_PIN_HEIGHT = 58.dp
private const val NEAREST = 17.0
private const val MAX_NUMBERS = 2
