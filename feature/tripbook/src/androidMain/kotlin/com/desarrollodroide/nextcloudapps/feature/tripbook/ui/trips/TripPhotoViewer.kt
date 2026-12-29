package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.trips

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.LARGE_PX
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.TripPhotoImage
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.dateText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.openInMaps
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.title
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.ImageAccess
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.PhotoViewer
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.components.openOutside
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDetails
import com.desarrollodroide.nextcloudapps.model.tripbook.TripPhoto
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** The photos of a stop, or the loose ones of a day, on the whole screen. */
@Composable
fun TripPhotoViewer(
    photos: List<TripPhoto>,
    initialId: String,
    trip: TripDetails,
    images: ImageAccess?,
    actions: TripActions,
    onDismiss: () -> Unit,
) {
    var moved by remember { mutableStateOf<TripPhoto?>(null) }
    val context = LocalContext.current
    PhotoViewer(
        count = photos.size,
        initialPage = photos.indexOfFirst { it.id == initialId }.coerceAtLeast(0),
        onDismiss = onDismiss,
        caption = { page ->
            photos.getOrNull(page)?.let { photo ->
                val stop = trip.stops.firstOrNull { it.id == photo.stopId }?.title()
                val taken = photo.takenAt?.let { "${dateText(it.take(DATE))}, ${it.substring(DATE + 1).take(HOUR)}" }
                listOfNotNull(stop, taken).joinToString("\n")
            }
        },
        actions = { page ->
            photos.getOrNull(page)?.let { photo ->
                PhotoMenu(
                    onSetCover = { actions.onSetCover(photo.id) },
                    onMove = { moved = photo },
                    // From its first photo on it would be the same stop.
                    onSplit = trip.stops.firstOrNull { it.id == photo.stopId }?.takeIf { it.photos.first().id != photo.id }
                        ?.let { stop -> { actions.onSplitStop(stop.id, photo.id) } },
                    onOpenInFiles = photo.fileId?.let { file ->
                        images?.let { { context.openOutside(it.url("/index.php/f/$file").toUri()) } }
                    },
                    onOpenInMaps = photo.takeIf { it.hasPosition }?.let {
                        { context.openInMaps(it.latitude!!, it.longitude!!, trip.trip.name) }
                    },
                    onHide = { actions.onHidePhoto(photo.id, true) }
                )
            }
        }
    ) { page, modifier ->
        photos.getOrNull(page)?.let {
            val description = stringResource(R.string.tripbook_photo_of, trip.trip.name)
            TripPhotoImage(it, images, description, modifier, LARGE_PX, ContentScale.Fit)
        }
    }
    moved?.let { photo ->
        MoveDialog(photo, trip, onDismiss = { moved = null }) { stopId ->
            moved = null
            actions.onMovePhoto(photo.id, stopId)
        }
    }
}

@Composable
private fun PhotoMenu(
    onSetCover: () -> Unit,
    onMove: () -> Unit,
    onSplit: (() -> Unit)?,
    onOpenInFiles: (() -> Unit)?,
    onOpenInMaps: (() -> Unit)?,
    onHide: () -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    fun choose(action: () -> Unit): () -> Unit = {
        isOpen = false
        action()
    }
    Box {
        TopBarButton(
            Icons.Filled.MoreVert, stringResource(UiR.string.common_more_options), { isOpen = true },
            Modifier.testTag("tb_photo_menu")
        )
        AppDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            AppDropdownMenuItem(
                stringResource(R.string.tripbook_use_as_trip_cover), Icons.Filled.Wallpaper, choose(onSetCover),
                accent = AppMenuAccent.Purple
            )
            AppDropdownMenuItem(
                stringResource(R.string.tripbook_move_to_another_stop), Icons.AutoMirrored.Filled.DriveFileMove,
                choose(onMove), accent = AppMenuAccent.Blue
            )
            onSplit?.let {
                AppDropdownMenuItem(
                    stringResource(R.string.tripbook_new_stop_from_here), Icons.AutoMirrored.Filled.CallSplit, choose(it),
                    accent = AppMenuAccent.Green
                )
            }
            onOpenInFiles?.let {
                AppDropdownMenuItem(
                    stringResource(R.string.tripbook_open_in_files), Icons.AutoMirrored.Filled.OpenInNew, choose(it),
                    accent = AppMenuAccent.Blue
                )
            }
            onOpenInMaps?.let {
                AppDropdownMenuItem(
                    stringResource(R.string.tripbook_open_in_maps), Icons.Filled.Map, choose(it), accent = AppMenuAccent.Green
                )
            }
            AppDropdownMenuItem(
                stringResource(R.string.tripbook_hide_photo), Icons.Filled.VisibilityOff, choose(onHide),
                accent = AppMenuAccent.Orange, modifier = Modifier.testTag("tb_photo_hide")
            )
        }
    }
}

@Composable
private fun MoveDialog(photo: TripPhoto, trip: TripDetails, onDismiss: () -> Unit, onChoose: (String?) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tripbook_move_to_another_stop)) },
        text = {
            LazyColumn {
                items(trip.stops.size) { index ->
                    val stop = trip.stops[index]
                    if (stop.id != photo.stopId) MoveOption("${stop.number}. ${stop.title()}") { onChoose(stop.id) }
                }
                if (photo.stopId != null) {
                    item { MoveOption(stringResource(R.string.tripbook_no_stop)) { onChoose(null) } }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) } }
    )
}

@Composable
private fun MoveOption(text: String, onClick: () -> Unit) = ListItem(
    headlineContent = { Text(text) },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick)
)

/** The photos that were taken out of the trip. Touching one puts it back. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HiddenPhotosSheet(photos: List<TripPhoto>, images: ImageAccess?, onShow: (String) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Text(
            stringResource(R.string.tripbook_hidden_photos),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(horizontal = 20.dp)
        )
        Text(
            stringResource(R.string.tripbook_hidden_photos_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
        )
        LazyVerticalGrid(
            columns = GridCells.Adaptive(100.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.navigationBarsPadding().padding(16.dp)
        ) {
            items(photos, key = { it.id }) { photo ->
                TripPhotoImage(
                    photo, images,
                    contentDescription = stringResource(R.string.tripbook_show_again),
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(role = Role.Button) { onShow(photo.id) }
                )
            }
        }
    }
}

private const val DATE = 10
private const val HOUR = 5
