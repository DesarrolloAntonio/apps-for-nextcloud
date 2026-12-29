package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.LARGE_PX
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.PlaceImage
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.readImage
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.style
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.ImageAccess
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.PickedImage
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.trips.NoteDialog
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConfirmDeleteDialog
import com.desarrollodroide.nextcloudapps.feature.ui.components.PhotoViewer
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem
import com.desarrollodroide.nextcloudapps.model.tripbook.PlacePhoto
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookLimits
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlinx.coroutines.launch

/** What can be done with the photos of a place. */
data class PlacePhotoActions(
    /** They are read later, one by one: several whole photos at the same time are a lot of memory. */
    val onAdd: (List<suspend () -> PickedImage?>) -> Unit,
    val onSetCover: (photoId: String) -> Unit,
    /** Among the photos of the place: -1 is one before, and 1 one after. */
    val onMove: (photoId: String, by: Int) -> Unit,
    /** The text and the one it started from. */
    val onSetCaption: (photoId: String, caption: String, before: String) -> Unit,
    val onDelete: (photoId: String) -> Unit,
)

/** Opens the photo picker of the system, which gives the app only what is chosen: no permission is needed. */
@Composable
fun rememberPhotoPicker(actions: PlacePhotoActions): () -> Unit {
    // Not the screen: the user can leave it while they are being read.
    val context = LocalContext.current.applicationContext
    val launcher = rememberLauncherForActivityResult(PickMultipleVisualMedia(MAX_PHOTOS)) { uris ->
        if (uris.isNotEmpty()) actions.onAdd(uris.map { uri -> suspend { context.readImage(uri) } })
    }
    return { launcher.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
}

@Composable
fun PlacePhotoViewer(
    item: PlaceItem,
    photos: List<PlacePhoto>,
    initialId: String,
    images: ImageAccess?,
    actions: PlacePhotoActions,
    onDismiss: () -> Unit,
) {
    // In the order it opened with: a new cover goes to the front of the place, and the photo in view would be another one.
    val order = rememberSaveable { ArrayList(photos.map { it.id }) }
    val shown = order.mapNotNull { id -> photos.firstOrNull { it.id == id } }
    var captionedId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletedId by rememberSaveable { mutableStateOf<String?>(null) }
    PhotoViewer(
        count = shown.size,
        initialPage = shown.indexOfFirst { it.id == initialId }.coerceAtLeast(0),
        onDismiss = onDismiss,
        caption = { page ->
            // The licence of a photo that is not the user's asks for its author to be seen.
            shown.getOrNull(page)?.let { listOfNotNull(it.caption, it.attribution).filter(String::isNotBlank) }
                ?.joinToString("\n")?.takeIf { it.isNotEmpty() }
        },
        actions = { page ->
            shown.getOrNull(page)?.let { photo ->
                val index = item.photos.indexOfFirst { it.id == photo.id }
                PhotoMenu(
                    onSetCover = { actions.onSetCover(photo.id) },
                    onMoveEarlier = if (index > 0) ({ actions.onMove(photo.id, -1) }) else null,
                    onMoveLater = if (index in 0..<item.photos.lastIndex) ({ actions.onMove(photo.id, 1) }) else null,
                    onCaption = { captionedId = photo.id },
                    onDelete = { deletedId = photo.id }
                )
            }
        }
    ) { page, modifier ->
        shown.getOrNull(page)?.let {
            PlaceImage(
                it, images, item.category.style, modifier,
                sizePx = LARGE_PX,
                // Its caption is read apart, and most of them have none.
                contentDescription = stringResource(R.string.tripbook_photo_of, item.place.name),
                contentScale = ContentScale.Fit, hasBackground = false
            )
        }
    }
    photos.firstOrNull { it.id == captionedId }?.let { photo ->
        NoteDialog(
            stringResource(R.string.tripbook_caption), photo.caption.orEmpty(), onDismiss = { captionedId = null },
            maxLength = TripbookLimits.CAPTION
        ) { text, before ->
            captionedId = null
            actions.onSetCaption(photo.id, text, before)
        }
    }
    photos.firstOrNull { it.id == deletedId }?.let { photo ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.tripbook_delete_photo_title),
            text = stringResource(R.string.tripbook_delete_photo_text),
            onDismiss = { deletedId = null },
            onConfirm = {
                deletedId = null
                actions.onDelete(photo.id)
            }
        )
    }
}

@Composable
private fun PhotoMenu(
    onSetCover: () -> Unit,
    onMoveEarlier: (() -> Unit)?,
    onMoveLater: (() -> Unit)?,
    onCaption: () -> Unit,
    onDelete: () -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    fun choose(action: () -> Unit): () -> Unit = {
        isOpen = false
        action()
    }
    Box {
        TopBarButton(Icons.Filled.MoreVert, stringResource(UiR.string.common_more_options), { isOpen = true })
        AppDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            AppDropdownMenuItem(
                stringResource(R.string.tripbook_use_as_cover), Icons.Filled.Wallpaper, choose(onSetCover),
                accent = AppMenuAccent.Purple
            )
            onMoveEarlier?.let {
                AppDropdownMenuItem(
                    stringResource(R.string.tripbook_move_photo_earlier), Icons.AutoMirrored.Filled.ArrowBack, choose(it)
                )
            }
            onMoveLater?.let {
                AppDropdownMenuItem(
                    stringResource(R.string.tripbook_move_photo_later), Icons.AutoMirrored.Filled.ArrowForward, choose(it)
                )
            }
            AppDropdownMenuItem(
                stringResource(R.string.tripbook_edit_caption), Icons.Filled.Edit, choose(onCaption),
                accent = AppMenuAccent.Blue
            )
            AppDropdownMenuItem(
                stringResource(R.string.tripbook_delete_photo), Icons.Filled.Delete, choose(onDelete), isDestructive = true
            )
        }
    }
}

private const val MAX_PHOTOS = 20
