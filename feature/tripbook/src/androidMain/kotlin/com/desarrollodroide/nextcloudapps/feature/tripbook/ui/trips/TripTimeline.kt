package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.trips

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.TripPhotoImage
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.dayAccent
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.hoursText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.longText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.shortText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.text
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.title
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.ImageAccess
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.TaskListMarkdown
import com.desarrollodroide.nextcloudapps.feature.ui.components.colors
import com.desarrollodroide.nextcloudapps.model.tripbook.Place
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDay
import com.desarrollodroide.nextcloudapps.model.tripbook.TripLeg
import com.desarrollodroide.nextcloudapps.model.tripbook.TripPhoto
import com.desarrollodroide.nextcloudapps.model.tripbook.TripStop
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/**
 * The days of the trip to choose from, each with its colour. Null is all of them.
 *
 * @param isBesideMap with the map right beside it, the row fades out before reaching it: cut by its edge, the days seem to
 *   go under.
 */
@Composable
fun DayChips(
    days: List<TripDay>,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    isBesideMap: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .fillMaxWidth()
            .then(if (isBesideMap) Modifier.fadingAtTheSides() else Modifier)
            .horizontalScroll(rememberScrollState())
            // At the end of the row the last day is out of the fading part.
            .padding(start = 16.dp, end = if (isBesideMap) 16.dp + FADE else 16.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .height(48.dp)
                .clip(if (selected == null) CircleShape else DAY_SHAPE)
                .background(if (selected == null) scheme.primary else scheme.surfaceContainerHigh)
                .selectable(selected == null, role = Role.Tab) { onSelect(null) }
                .padding(horizontal = 18.dp)
                .testTag("tb_day_all")
        ) {
            Text(
                stringResource(R.string.tripbook_all_days),
                style = MaterialTheme.typography.labelLarge,
                color = if (selected == null) scheme.onPrimary else scheme.onSurface
            )
        }
        days.forEach { day ->
            val isOn = day.number == selected
            val pair = dayAccent(day.number).colors()
            val (back, ink) = if (isOn) pair.onContainer to pair.container else pair.container to pair.onContainer
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .height(48.dp)
                    .clip(if (isOn) CircleShape else DAY_SHAPE)
                    .background(back)
                    .selectable(isOn, role = Role.Tab) { onSelect(day.number) }
                    .padding(start = 8.dp, end = 16.dp)
                    .testTag("tb_day_${day.number}")
            ) {
                Box(Modifier.size(32.dp).background(ink, CircleShape), contentAlignment = Alignment.Center) {
                    Text("${day.number}", style = MaterialTheme.typography.titleSmall, color = back)
                }
                Text(day.shortText(), style = MaterialTheme.typography.labelLarge, color = ink)
            }
        }
    }
}

@Composable
fun DayHeader(day: TripDay, onAddStop: () -> Unit, onEditNote: (() -> Unit)?, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.tripbook_day_number, day.number),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                day.longText(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(start = 10.dp)
            )
            if (onEditNote != null) {
                IconButton(onClick = onEditNote, modifier = Modifier.testTag("tb_day_note_${day.number}")) {
                    Icon(
                        Icons.Filled.Edit,
                        stringResource(R.string.tripbook_edit_day_note),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            TextButton(onClick = onAddStop, modifier = Modifier.testTag("tb_add_stop_${day.number}")) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.tripbook_add_stop), modifier = Modifier.padding(start = 4.dp))
            }
        }
        day.note?.takeIf { it.isNotBlank() }?.let { TaskListMarkdown(it, Modifier.fillMaxWidth()) }
    }
}

/** A stop with its number on the line of the day, what there is of it, and the way to the next one. */
@Composable
fun StopItem(
    stop: TripStop,
    dayNumber: Int,
    /** The way to the next stop, and the day of that one, whose colour it takes. */
    leg: Pair<TripLeg, Int>?,
    images: ImageAccess?,
    onPhotoClick: (TripPhoto) -> Unit,
    onOpenPlace: (String) -> Unit,
    onAnswer: (wasThere: Boolean) -> Unit,
    menu: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = dayAccent(dayNumber).colors()
    Column(modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.timeline(colors.onContainer, from = 20.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(40.dp).background(colors.onContainer, DAY_SHAPE)
            ) {
                Text(
                    "${stop.number}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.container
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f).padding(bottom = 16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 40.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(stop.title(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        StopDetails(stop, onOpenPlace)
                    }
                    menu()
                }
                stop.suggestedPlace?.let { Suggestion(it, onAnswer) }
                if (stop.photos.isNotEmpty()) PhotoRow(stop.photos, images, stop.title(), onPhotoClick)
                stop.stop.note?.takeIf { it.isNotBlank() }?.let { TaskListMarkdown(it, Modifier.fillMaxWidth()) }
            }
        }
        // Two stops in the same place: there is no way to speak of.
        leg?.takeIf { (way, _) -> way.distanceM >= MIN_WAY_M }?.let { (way, day) -> LegRow(way, day) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StopDetails(stop: TripStop, onOpenPlace: (String) -> Unit) {
    val hours = stop.hoursText()
    val place = stop.place
    if (hours == null && place == null) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        hours?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        place?.let {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { onOpenPlace(it.id) }
                    .padding(vertical = 4.dp)
            ) {
                Icon(
                    Icons.Filled.Place,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
                // The name is already the one of the stop unless the user gave it another.
                Text(
                    if (stop.stop.name.isNullOrBlank() || stop.stop.name == it.name)
                        stringResource(R.string.tripbook_in_your_places) else it.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/** A place of the user is near: the app does not decide on its own that they were there. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Suggestion(place: Place, onAnswer: (Boolean) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(stringResource(R.string.tripbook_is_this_place, place.name), style = MaterialTheme.typography.bodyMedium)
        // What a yes does cannot be seen from here.
        if (!place.isVisited) {
            Text(
                stringResource(R.string.tripbook_will_be_visited),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
            FilledTonalButton(onClick = { onAnswer(true) }) { Text(stringResource(R.string.tripbook_yes_it_is)) }
            TextButton(onClick = { onAnswer(false) }) { Text(stringResource(R.string.tripbook_no)) }
        }
    }
}

/** One row of photos: the last one says how many more there are. */
@Composable
fun PhotoRow(
    photos: List<TripPhoto>,
    images: ImageAccess?,
    name: String,
    onClick: (TripPhoto) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val inRow = (maxWidth / MIN_PHOTO).toInt().coerceIn(3, MAX_IN_ROW)
        val size = (maxWidth - GAP * (inRow - 1)) / inRow
        Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
            photos.take(inRow).forEachIndexed { index, photo ->
                val more = if (index == inRow - 1) photos.size - inRow else 0
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(size).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { onClick(photo) }
                ) {
                    TripPhotoImage(
                        photo, images,
                        contentDescription = stringResource(R.string.tripbook_photo_of, name),
                        modifier = Modifier.size(size)
                    )
                    if (more > 0) {
                        val spoken = pluralStringResource(R.plurals.tripbook_more_photos, more, more)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(size)
                                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f))
                                .semantics { contentDescription = spoken }
                        ) {
                            Text(
                                "+$more",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegRow(leg: TripLeg, day: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .timeline(dayAccent(day).colors().onContainer)
            .padding(start = 52.dp)
    ) {
        Icon(
            if (leg.onFoot) Icons.AutoMirrored.Filled.DirectionsWalk else Icons.Filled.DirectionsCar,
            contentDescription = stringResource(if (leg.onFoot) R.string.tripbook_on_foot else R.string.tripbook_by_car),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Text(leg.text(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * The line of the day, under the number. It is drawn and not laid out: to be as tall as the photos it would have to ask
 * them how tall they will be, which they cannot say.
 */
private fun Modifier.timeline(color: Color, from: Dp = 0.dp): Modifier = drawBehind {
    val x = 20.dp.toPx().let { if (layoutDirection == LayoutDirection.Ltr) it else size.width - it }
    drawLine(color, Offset(x, from.toPx()), Offset(x, size.height), strokeWidth = 4.dp.toPx())
}

/** [onMoveUp] and [onMoveDown] are null where there is nowhere to go inside the day. */
@Composable
fun StopMenu(
    stop: TripStop,
    onEdit: () -> Unit,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
    /** Its photos go to the one before. Null in the first one, or without photos to move. */
    onMerge: (() -> Unit)?,
    onDelete: () -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    fun choose(action: () -> Unit): () -> Unit = {
        isOpen = false
        action()
    }
    Box {
        IconButton(onClick = { isOpen = true }, modifier = Modifier.testTag("tb_stop_menu_${stop.number}")) {
            Icon(
                Icons.Filled.MoreVert,
                stringResource(R.string.tripbook_options_for, stop.title()),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        AppDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            AppDropdownMenuItem(
                stringResource(UiR.string.common_edit), Icons.Filled.Edit, choose(onEdit), accent = AppMenuAccent.Blue,
                modifier = Modifier.testTag("tb_stop_edit")
            )
            onMoveUp?.let {
                AppDropdownMenuItem(stringResource(R.string.tripbook_move_up), Icons.Filled.ArrowUpward, choose(it))
            }
            onMoveDown?.let {
                AppDropdownMenuItem(stringResource(R.string.tripbook_move_down), Icons.Filled.ArrowDownward, choose(it))
            }
            onMerge?.let {
                AppDropdownMenuItem(
                    stringResource(R.string.tripbook_join_with_previous), Icons.AutoMirrored.Filled.MergeType, choose(it),
                    accent = AppMenuAccent.Purple
                )
            }
            AppDropdownMenuItem(
                stringResource(R.string.tripbook_delete_stop), Icons.Filled.Delete, choose(onDelete), isDestructive = true,
                modifier = Modifier.testTag("tb_stop_delete")
            )
        }
    }
}

private val FADE = 28.dp

/** Whole between the margins of the cards. */
private fun Modifier.fadingAtTheSides(): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val margin = 16.dp.toPx() / size.width
        val end = 1 - margin
        drawRect(
            Brush.horizontalGradient(
                0f to Color.Transparent, margin to Color.Black,
                end - FADE.toPx() / size.width to Color.Black, end to Color.Transparent
            ),
            blendMode = BlendMode.DstIn
        )
    }

private val DAY_SHAPE = RoundedCornerShape(14.dp)
private val GAP = 8.dp
private val MIN_PHOTO = 84.dp
private const val MAX_IN_ROW = 6
private const val MIN_WAY_M = 50
