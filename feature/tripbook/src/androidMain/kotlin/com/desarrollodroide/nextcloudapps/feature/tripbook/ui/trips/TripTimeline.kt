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
import androidx.compose.material.icons.automirrored.filled.NotListedLocation
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOff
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.TaskListMarkdown
import com.desarrollodroide.nextcloudapps.feature.ui.components.asShape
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
    /** The way to the next stop, that may be of the next day. */
    leg: TripLeg?,
    isFirstOfDay: Boolean,
    isLastOfDay: Boolean,
    images: ImageAccess?,
    onPhotoClick: (TripPhoto) -> Unit,
    onOpenPlace: (String) -> Unit,
    onAnswer: (wasThere: Boolean) -> Unit,
    menu: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Two stops in the same place: there is no way to speak of.
    val way = leg?.takeIf { it.distanceM >= MIN_WAY_M }
    Column(modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(MARK_GAP),
            modifier = Modifier.dayLine(
                MaterialTheme.colorScheme.outlineVariant,
                isAbove = !isFirstOfDay,
                isBelow = !isLastOfDay || way != null
            )
        ) {
            StopMark(stop.number, dayNumber)
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f).padding(bottom = 12.dp)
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
        way?.let { LegRow(it, isToNextDay = isLastOfDay) }
    }
}

/** The number of the stop, with the colour of its day: the same as its pin on the map. */
@Composable
private fun StopMark(number: Int, day: Int) {
    val colors = dayAccent(day).colors()
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .padding(top = MARK_TOP)
            .size(MARK_SLOT)
            .padding(MARK_MARGIN)
            .background(colors.onContainer, ExpressiveShape.Cookie.asShape())
    ) {
        Text(
            "$number",
            // As large as the mark allows, which does not grow with the text of the device.
            fontSize = with(LocalDensity.current) { 14.dp.toSp() },
            fontWeight = FontWeight.Bold,
            color = colors.container
        )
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
private fun LegRow(leg: TripLeg, isToNextDay: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .legLine(scheme.outlineVariant, fades = isToNextDay)
            .padding(start = MARK_SLOT + MARK_GAP, bottom = 12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .background(scheme.surfaceContainerHigh, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Icon(
                if (leg.onFoot) Icons.AutoMirrored.Filled.DirectionsWalk else Icons.Filled.DirectionsCar,
                contentDescription = stringResource(if (leg.onFoot) R.string.tripbook_on_foot else R.string.tripbook_by_car),
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Text(leg.text(), style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
        }
    }
}

/**
 * The line of the day beside a stop, that leaves some room around its number. It is drawn and not laid out: to be as tall
 * as the photos it would have to ask them how tall they will be, which they cannot say.
 */
private fun Modifier.dayLine(color: Color, isAbove: Boolean, isBelow: Boolean): Modifier = drawBehind {
    val top = MARK_TOP.toPx()
    if (isAbove) line(SolidColor(color), 0f, top)
    if (isBelow) line(SolidColor(color), top + MARK_SLOT.toPx(), size.height)
}

/** It goes on beside the way to the next stop. If that one is of the next day it fades out, because the line ends here. */
private fun Modifier.legLine(color: Color, fades: Boolean): Modifier = drawBehind {
    line(if (fades) Brush.verticalGradient(listOf(color, Color.Transparent)) else SolidColor(color), 0f, size.height)
}

private fun DrawScope.line(brush: Brush, from: Float, to: Float) {
    val x = (MARK_SLOT / 2).toPx().let { if (layoutDirection == LayoutDirection.Ltr) it else size.width - it }
    drawLine(brush, Offset(x, from), Offset(x, to), strokeWidth = 3.dp.toPx())
}

/** [onMoveUp] and [onMoveDown] are null where there is nowhere to go inside the day. */
@Composable
fun StopMenu(
    stop: TripStop,
    onEdit: () -> Unit,
    onMoveUp: (() -> Unit)?,
    onMoveDown: (() -> Unit)?,
    onSaveAsPlace: () -> Unit,
    /** Takes back what was said of its place: that it was there, or that it was not. */
    onForgetPlace: () -> Unit,
    /** The stop goes into the one before. Null in the first one of the trip. */
    onMergeWithPrevious: (() -> Unit)?,
    /** The next one comes into this one. Null in the last one. */
    onMergeWithNext: (() -> Unit)?,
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
            if (!stop.stop.isConfirmed) {
                AppDropdownMenuItem(
                    stringResource(R.string.tripbook_save_as_place), Icons.Filled.AddLocationAlt, choose(onSaveAsPlace),
                    accent = AppMenuAccent.Green, modifier = Modifier.testTag("tb_stop_save_as_place")
                )
            }
            if (stop.stop.match != null) {
                val isLinked = stop.stop.isConfirmed
                AppDropdownMenuItem(
                    stringResource(if (isLinked) R.string.tripbook_unlink_place else R.string.tripbook_suggest_again),
                    if (isLinked) Icons.Filled.LocationOff else Icons.AutoMirrored.Filled.NotListedLocation,
                    choose(onForgetPlace), accent = AppMenuAccent.Orange,
                    modifier = Modifier.testTag("tb_stop_forget_place")
                )
            }
            onMergeWithPrevious?.let {
                AppDropdownMenuItem(
                    stringResource(R.string.tripbook_join_with_previous), Icons.AutoMirrored.Filled.MergeType, choose(it),
                    accent = AppMenuAccent.Purple
                )
            }
            onMergeWithNext?.let {
                AppDropdownMenuItem(
                    stringResource(R.string.tripbook_join_with_next), Icons.AutoMirrored.Filled.MergeType, choose(it),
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

/** The mark of a stop is in the middle of the row of its name. */
private val MARK_TOP = 2.dp
private val MARK_SLOT = 36.dp
private val MARK_MARGIN = 3.dp
private val MARK_GAP = 12.dp
private val GAP = 8.dp
private val MIN_PHOTO = 84.dp
private const val MAX_IN_ROW = 6
private const val MIN_WAY_M = 50
