package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.trips

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.MapPadding
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.cameraFor
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.toItem
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.LARGE_PX
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.PreviewData
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.TripPhotoImage
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.dateRangeText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.ImageAccess
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.PHOTO_SCRIM
import com.desarrollodroide.nextcloudapps.feature.ui.components.AccentColors
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.colors
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.tripbook.GeoPoint
import com.desarrollodroide.nextcloudapps.model.tripbook.TripFigures
import com.desarrollodroide.nextcloudapps.model.tripbook.TripItem
import com.desarrollodroide.nextcloudapps.tripbook.R

@Composable
fun TripCard(item: TripItem, images: ImageAccess?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val cover = item.cover
    val rose = ExpressiveAccent.Rose.colors()
    val ink = if (cover != null) Color.White else rose.onContainer
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(222.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(rose.container)
            .clickable(onClick = onClick)
    ) {
        if (cover != null) {
            TripPhotoImage(cover, images, contentDescription = null, Modifier.fillMaxSize(), sizePx = LARGE_PX)
            Box(Modifier.fillMaxSize().background(PHOTO_SCRIM))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(16.dp)) {
            if (item.isPlanned) CardBadge(Icons.Filled.Event, stringResource(R.string.tripbook_trip_planned))
            if (item.isShared) CardBadge(Icons.Filled.Link, stringResource(R.string.tripbook_trip_shared))
        }
        Column(Modifier.fillMaxSize()) {
            // The room that the text leaves: with a name of two lines, the pins would be on it.
            val above = Modifier.fillMaxWidth().weight(1f)
            if (cover == null) RouteSketch(item.points, rose, above) else Spacer(above)
            Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
                Text(
                    item.trip.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                dateRangeText(item.firstDate, item.lastDate)?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = ink)
                }
                Text(item.summary(), style = MaterialTheme.typography.bodyMedium, color = ink)
            }
        }
    }
}

/** `4 days · 3 stops · 24 photos`, without what is not there. */
@Composable
private fun TripItem.summary(): String = countsText(dayCount, stopCount, photoCount)

@Composable
fun tripFiguresText(figures: TripFigures): String = countsText(figures.days, figures.stops, figures.photos)

@Composable
private fun countsText(dayCount: Int, stopCount: Int, photoCount: Int): String = buildList {
    if (dayCount > 0) add(pluralStringResource(R.plurals.tripbook_days_count, dayCount, dayCount))
    if (stopCount > 0) add(pluralStringResource(R.plurals.tripbook_stops_count, stopCount, stopCount))
    if (photoCount > 0) add(pluralStringResource(R.plurals.tripbook_photos_count, photoCount, photoCount))
}.joinToString(" · ")

@Composable
private fun CardBadge(icon: ImageVector, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .padding(start = 10.dp, top = 6.dp, end = 12.dp, bottom = 6.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** Where the stops are among themselves, for a trip that has no photos to show. */
@Composable
private fun RouteSketch(points: List<GeoPoint>, colors: AccentColors, modifier: Modifier = Modifier) {
    if (points.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.CenterEnd) {
            Icon(
                Icons.Filled.Luggage,
                contentDescription = null,
                tint = colors.onContainer.copy(alpha = 0.35f),
                modifier = Modifier.padding(end = 28.dp).size(72.dp)
            )
        }
        return
    }
    val measurer = rememberTextMeasurer()
    val style = TextStyle(
        color = colors.container,
        fontWeight = FontWeight.Bold,
        fontSize = MaterialTheme.typography.labelMedium.fontSize
    )
    Canvas(modifier) {
        // To the right and under the label of the card.
        val padding = MapPadding(left = 130.0, top = 34.0, right = 40.0, bottom = 18.0)
        val camera = cameraFor(points, size.width.toDp().value.toDouble(), size.height.toDp().value.toDouble(), padding, 9.0)
            ?: return@Canvas
        val places = points.map { point ->
            val offset = camera.offsetOf(point)
            Offset(center.x + offset.x.dp.toPx(), center.y + offset.y.dp.toPx())
        }
        val path = Path().apply {
            moveTo(places.first().x, places.first().y)
            places.zipWithNext { from, to -> quadraticTo(from.x, (from.y + to.y) / 2, to.x, to.y) }
        }
        val dots = PathEffect.dashPathEffect(floatArrayOf(1f, 11.dp.toPx()))
        drawPath(path, colors.onContainer, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, pathEffect = dots))
        places.forEachIndexed { index, place ->
            drawCircle(colors.onContainer, 13.dp.toPx(), place)
            val number = measurer.measure("${index + 1}", style)
            drawText(number, topLeft = Offset(place.x - number.size.width / 2f, place.y - number.size.height / 2f))
        }
    }
}

@ThemePreviews
@Composable
private fun TripCardPreview() = AppTheme {
    TripCard(PreviewData.trip.toItem(), images = null, onClick = {}, Modifier.padding(16.dp))
}
