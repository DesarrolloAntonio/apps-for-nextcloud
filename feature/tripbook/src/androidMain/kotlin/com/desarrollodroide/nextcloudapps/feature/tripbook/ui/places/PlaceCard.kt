package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.CategoryMarkOver
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.LARGE_PX
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.PlaceImage
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.PreviewData
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.durationText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.growingWithText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.name
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.style
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.ImageAccess
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.colors
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem
import com.desarrollodroide.nextcloudapps.tripbook.R

@Composable
fun PlaceCard(
    item: PlaceItem,
    images: ImageAccess?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
) {
    val place = item.place
    val style = item.category.style
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(Modifier.fillMaxWidth()) {
            Box {
                PlaceImage(item.cover, images, style, Modifier.fillMaxWidth().height(116.dp))
                if (place.isVisited) {
                    VisitedBadge(Modifier.align(Alignment.TopEnd).padding(10.dp))
                }
                CategoryMarkOver(
                    style, item.cover != null, 42.dp, Modifier.align(Alignment.BottomStart).offset(x = 12.dp, y = 18.dp)
                )
            }
            Column(Modifier.padding(start = 14.dp, top = 24.dp, end = 14.dp, bottom = 14.dp)) {
                NameAndPlace(place.name, place.locationText?.takeIf { it.isNotBlank() } ?: item.category.name())
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 6.dp).heightIn(min = 18.dp)
                ) {
                    DriveTime(item)
                    Spacer(Modifier.weight(1f))
                    place.rating?.let { RatingLabel(it) }
                }
            }
        }
    }
}

/** Always as tall as a name of two lines, so that the cards of a row are the same height. */
@Composable
private fun NameAndPlace(name: String, where: String) {
    val nameStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
    val whereStyle = MaterialTheme.typography.bodySmall
    Box {
        Column(Modifier.clearAndSetSemantics { }) {
            Text("", style = nameStyle, minLines = 2)
            Text("", style = whereStyle)
        }
        Column {
            Text(name, style = nameStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                where,
                style = whereStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Nothing when the server has not worked it out. */
@Composable
fun DriveTime(item: PlaceItem, modifier: Modifier = Modifier) {
    val seconds = item.travel?.takeIf { it.isKnown }?.durationS ?: return
    val text = durationText(seconds)
    val spoken = stringResource(R.string.tripbook_drive_from_home, text)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = spoken }
    ) {
        Icon(
            Icons.Filled.DirectionsCar,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun RatingLabel(rating: Int, modifier: Modifier = Modifier) {
    val spoken = pluralStringResource(R.plurals.tripbook_stars, rating, rating)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = spoken }
    ) {
        Icon(
            Icons.Filled.Star,
            contentDescription = null,
            tint = starColor(),
            modifier = Modifier.size(15.dp)
        )
        Text(rating.toString(), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
}

/** The ink of the gold accent: it is read on any background of the theme. */
@Composable
fun starColor(): Color = ExpressiveAccent.Gold.colors().onContainer

@Composable
private fun VisitedBadge(modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .padding(start = 7.dp, top = 4.dp, end = 10.dp, bottom = 4.dp)
    ) {
        Icon(
            Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = ExpressiveAccent.Sage.colors().onContainer,
            modifier = Modifier.size(15.dp)
        )
        Text(
            stringResource(R.string.tripbook_visited),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** What is still to be visited, with the photo of one of the places. */
@Composable
fun NextAdventuresCard(
    item: PlaceItem,
    plannedCount: Int,
    images: ImageAccess?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(168.dp.growingWithText())
            .clip(RoundedCornerShape(28.dp))
            .clickable(onClick = onClick)
    ) {
        PlaceImage(item.cover, images, item.category.style, Modifier.fillMaxSize(), sizePx = LARGE_PX, glyphSize = 64.dp)
        Box(Modifier.fillMaxSize().background(PHOTO_SCRIM))
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.tripbook_your_next_adventures),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    pluralStringResource(R.plurals.tripbook_places_to_visit, plannedCount, plannedCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White
                )
            }
            Text(
                item.place.name,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(0.5f, fill = false)
            )
        }
    }
}

/** Makes white text readable on any photo. */
val PHOTO_SCRIM = Brush.verticalGradient(0.3f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.72f))

@ThemePreviews
@Composable
private fun PlaceCardPreview() = AppTheme {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(16.dp).width(360.dp)) {
        PlaceCard(PreviewData.visited, images = null, onClick = {}, Modifier.weight(1f))
        PlaceCard(PreviewData.planned, images = null, onClick = {}, Modifier.weight(1f), isSelected = true)
    }
}
