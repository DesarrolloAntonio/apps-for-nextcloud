package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.CategoryGlyph
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.CategoryStyle
import com.desarrollodroide.nextcloudapps.feature.ui.components.AccentColors
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.asShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.colors
import com.desarrollodroide.nextcloudapps.model.tripbook.GeoPoint
import com.desarrollodroide.nextcloudapps.tripbook.R

/** The colours of a pin: what is planned stands out over what has been visited. */
@Composable
fun pinColors(isVisited: Boolean): AccentColors = if (isVisited) {
    val sage = ExpressiveAccent.Sage.colors()
    AccentColors(container = sage.onContainer, onContainer = sage.container)
} else {
    AccentColors(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
}

/** A place on the map, with 48 dp to touch whatever its size. */
@Composable
fun PlacePin(
    name: String,
    style: CategoryStyle,
    isVisited: Boolean,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val colors = pinColors(isVisited)
    val shape = if (isSelected) style.shape.asShape() else RoundedCornerShape(13.dp)
    val size = if (isSelected) 52.dp else 38.dp
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(if (isSelected) 56.dp else 48.dp)
            .then(if (onClick != null) Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) {
                contentDescription = name
                selected = isSelected
            }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size)
                .shadow(4.dp, shape)
                .background(MaterialTheme.colorScheme.surface, shape)
                .padding(2.5.dp)
                .background(colors.container, shape)
        ) { CategoryGlyph(style, if (isSelected) 26.dp else 19.dp, colors) }
    }
}

/** Several places that would be one on top of another. */
@Composable
fun ClusterPin(count: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val spoken = pluralStringResource(R.plurals.tripbook_places_here, count, count)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .shadow(4.dp, CircleShape)
            .background(MaterialTheme.colorScheme.inverseSurface, CircleShape)
            .border(3.dp, MaterialTheme.colorScheme.surface, CircleShape)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = spoken }
    ) {
        Text(
            count.toString(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.inverseOnSurface
        )
    }
}

@Composable
fun HomePin(modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(40.dp)
            .shadow(3.dp, CircleShape)
            .background(MaterialTheme.colorScheme.surface, CircleShape)
    ) {
        Icon(
            Icons.Filled.Home,
            contentDescription = stringResource(R.string.tripbook_home),
            tint = ExpressiveAccent.Gold.colors().onContainer,
            modifier = Modifier.size(24.dp)
        )
    }
}

/** Where one place is. It does not move: touching it does what [onClick] says. */
@Composable
fun PlaceMiniMap(
    point: GeoPoint,
    name: String,
    style: CategoryStyle,
    isVisited: Boolean,
    clickLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = rememberTripbookMapState(point)
    LaunchedEffect(point) { state.fit(listOf(point), maxZoom = MINI_ZOOM) }
    Box(modifier.clip(RoundedCornerShape(28.dp))) {
        TripbookMap(
            state, Modifier.fillMaxSize(), isInteractive = false, onClick = { onClick() }, clickLabel = clickLabel
        ) { PlacePin(name, style, isVisited, Modifier.at(point)) }
        MapCredit(Modifier.align(Alignment.BottomStart).padding(8.dp))
    }
}

private const val MINI_ZOOM = 11.5
