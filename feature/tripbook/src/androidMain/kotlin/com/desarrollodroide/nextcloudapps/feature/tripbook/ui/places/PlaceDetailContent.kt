package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.CategoryMarkOver
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.LARGE_PX
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.NotesEditorGuard
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.NotesSection
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.PlaceImage
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.PreviewData
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.dateText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.name
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.openInMaps
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.rememberNotesEditor
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.style
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.travelText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map.PlaceMiniMap
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map.point
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.ImageAccess
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.AttributePanel
import com.desarrollodroide.nextcloudapps.feature.ui.components.AttributeRow
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConfirmDeleteDialog
import com.desarrollodroide.nextcloudapps.feature.ui.components.ExpressiveShape
import com.desarrollodroide.nextcloudapps.feature.ui.components.TagChip
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.components.openOutside
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.tripbook.CollectionItem
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCollection
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem
import com.desarrollodroide.nextcloudapps.model.tripbook.PlacePhoto
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceVisit
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What can be done with a place. */
data class PlaceActions(
    val onEdit: () -> Unit,
    val onVisitedChange: (Boolean) -> Unit,
    val onRate: (Int) -> Unit,
    /** The text and the one it started from. */
    val onDescriptionChange: (text: String, before: String) -> Unit,
    val onDelete: () -> Unit,
    val onCollectionChange: (collectionId: String, isIn: Boolean) -> Unit,
    val onNewCollection: (PlaceCollection) -> Unit,
    val onShowOnMap: () -> Unit,
    val photos: PlacePhotoActions,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaceDetailContent(
    item: PlaceItem,
    visits: List<PlaceVisit>,
    collections: List<CollectionItem>,
    images: ImageAccess?,
    actions: PlaceActions,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** It has been deleted elsewhere, and it is still here because the user is writing. */
    isGone: Boolean = false,
    onWritingChange: (Boolean) -> Unit = {},
) {
    val place = item.place
    val context = LocalContext.current
    var isDeleting by rememberSaveable(place.id) { mutableStateOf(false) }
    var isChoosingCollections by rememberSaveable(place.id) { mutableStateOf(false) }
    val notes = rememberNotesEditor(place.id)
    val isWriting = notes.draft != null
    LaunchedEffect(isWriting) { onWritingChange(isWriting) }
    var openPhotoId by rememberSaveable(place.id) { mutableStateOf<String?>(null) }
    val pickPhotos = rememberPhotoPicker(actions.photos)
    // The cover first, whatever its place among the photos.
    val photos = remember(item) {
        val cover = item.cover
        listOfNotNull(cover) + item.photos.filter { it.hasImage && it.id != cover?.id }
    }

    val scroll = rememberScrollState()
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(scroll)
                .navigationBarsPadding()
                .testTag("tb_place_detail")
        ) {
            Hero(
                item, photos, images,
                onPhotoClick = { openPhotoId = it },
                onAddPhotos = pickPhotos
            )

            Column(Modifier.widthIn(max = MAX_WIDTH).fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp)) {
                Text(place.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    listOfNotNull(item.category.name(), place.locationText?.takeIf { it.isNotBlank() })
                        .joinToString(" · "),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.widthIn(max = MAX_WIDTH).padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                Facts(item, visits, actions)
                place.point?.let { point ->
                    PlaceMiniMap(
                        point = point,
                        name = place.name,
                        style = item.category.style,
                        isVisited = place.isVisited,
                        clickLabel = stringResource(R.string.tripbook_open_in_maps),
                        onClick = { context.openInMaps(point.latitude, point.longitude, place.name) },
                        modifier = Modifier.fillMaxWidth().height(160.dp).testTag("tb_place_map")
                    )
                }
                NotesSection(
                    editor = notes,
                    notes = place.description.orEmpty(),
                    placeholder = stringResource(R.string.tripbook_notes_hint),
                    emptyText = stringResource(R.string.tripbook_no_notes),
                    inputTestTag = "tb_place_notes",
                    onChange = actions.onDescriptionChange,
                    isGone = isGone
                )
                val mine = collections.filter { it.id in item.collectionIds }
                if (place.tags.isNotEmpty() || mine.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        mine.forEach { CollectionLabel(it.collection.name) }
                        place.tags.forEach { TagChip(it) }
                    }
                }
            }
        }
        PlaceBar(
            item,
            actions,
            scroll,
            onEdit = { notes.leave(actions.onEdit) },
            onBackClick = { notes.leave(onBackClick) },
            onAddPhotos = pickPhotos,
            onChooseCollections = { isChoosingCollections = true },
            onDelete = { isDeleting = true }
        )
    }

    NotesEditorGuard(notes)
    openPhotoId?.let { id ->
        PlacePhotoViewer(item, photos, id, images, actions.photos, onDismiss = { openPhotoId = null })
    }
    if (isChoosingCollections) {
        PlaceCollectionsSheet(item, collections, actions.onCollectionChange, actions.onNewCollection) {
            isChoosingCollections = false
        }
    }
    if (isDeleting) {
        DeletePlaceDialog(place.name, onDismiss = { isDeleting = false }) {
            isDeleting = false
            actions.onDelete()
        }
    }
}

@Composable
fun DeletePlaceDialog(name: String, onDismiss: () -> Unit, onConfirm: () -> Unit) = ConfirmDeleteDialog(
    title = stringResource(R.string.tripbook_delete_place_title, name),
    text = stringResource(R.string.tripbook_delete_place_text),
    onDismiss = onDismiss,
    onConfirm = onConfirm,
    confirmTestTag = "tb_place_delete_confirm"
)

/**
 * It does not scroll: the way back is always there. Once the photo is gone it has a background, so that what is written
 * does not go under the clock.
 */
@Composable
private fun PlaceBar(
    item: PlaceItem,
    actions: PlaceActions,
    scroll: ScrollState,
    onEdit: () -> Unit,
    onBackClick: () -> Unit,
    onAddPhotos: () -> Unit,
    onChooseCollections: () -> Unit,
    onDelete: () -> Unit,
) {
    val photoHeight = with(LocalDensity.current) { (PHOTO_HEIGHT - BAR_HEIGHT).toPx() }
    val isOverPhoto by remember(photoHeight) { derivedStateOf { scroll.value < photoHeight } }
    val background by animateColorAsState(
        MaterialTheme.colorScheme.background.let { if (isOverPhoto) it.copy(alpha = 0f) else it }
    )
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind { drawRect(background) }
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        TopBarButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(UiR.string.common_back), onBackClick)
        Spacer(Modifier.weight(1f))
        TopBarButton(
            Icons.Filled.Edit, stringResource(UiR.string.common_edit), onEdit, Modifier.testTag("tb_place_edit")
        )
        PlaceMenu(item, actions, onAddPhotos, onChooseCollections, onDelete)
    }
}

/** The photos of the place, one by one, under the bar. */
@Composable
private fun Hero(
    item: PlaceItem,
    photos: List<PlacePhoto>,
    images: ImageAccess?,
    onPhotoClick: (String) -> Unit,
    onAddPhotos: () -> Unit,
) {
    val pager = rememberPagerState { photos.size }
    val style = item.category.style
    Box(Modifier.fillMaxWidth().height(324.dp)) {
        val shape = RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp)
        Box(Modifier.fillMaxWidth().height(PHOTO_HEIGHT).clip(shape)) {
            if (photos.isEmpty()) {
                PlaceImage(null, images, style, Modifier.fillMaxSize(), glyphSize = 96.dp)
            } else {
                HorizontalPager(state = pager, key = { photos.getOrNull(it)?.id ?: it }) { page ->
                    val photo = photos.getOrNull(page)
                    PlaceImage(
                        photo, images, style,
                        Modifier.fillMaxSize().clickable(role = Role.Button) { photo?.let { onPhotoClick(it.id) } },
                        sizePx = LARGE_PX,
                        glyphSize = 96.dp,
                        contentDescription = photo?.caption?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.tripbook_photo_of, item.place.name)
                    )
                }
            }
        }
        if (photos.isEmpty()) {
            FilledTonalButton(
                onClick = onAddPhotos,
                modifier = Modifier.align(Alignment.BottomEnd).offset(y = (-44).dp).padding(end = 16.dp).testTag("tb_add_photos")
            ) {
                Icon(Icons.Filled.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.tripbook_add_photos), Modifier.padding(start = 8.dp))
            }
        }
        CategoryMarkOver(style, photos.isNotEmpty(), 72.dp, Modifier.align(Alignment.BottomStart).padding(start = 20.dp))
        if (photos.size > 1) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(y = (-46).dp)
                    .padding(end = 20.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(start = 9.dp, top = 5.dp, end = 12.dp, bottom = 5.dp)
            ) {
                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(
                    stringResource(R.string.tripbook_photo_position, pager.currentPage + 1, photos.size),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun PlaceMenu(
    item: PlaceItem,
    actions: PlaceActions,
    onAddPhotos: () -> Unit,
    onChooseCollections: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val place = item.place
    var isOpen by remember { mutableStateOf(false) }
    fun choose(action: () -> Unit) {
        isOpen = false
        action()
    }
    Box {
        TopBarButton(
            Icons.Filled.MoreVert,
            stringResource(UiR.string.common_more_options),
            onClick = { isOpen = true },
            modifier = Modifier.testTag("tb_place_menu")
        )
        AppDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            AppDropdownMenuItem(
                text = stringResource(R.string.tripbook_add_photos),
                icon = Icons.Filled.AddAPhoto,
                accent = AppMenuAccent.Purple,
                onClick = { choose(onAddPhotos) }
            )
            AppDropdownMenuItem(
                text = stringResource(R.string.tripbook_collections),
                icon = Icons.Filled.Folder,
                accent = AppMenuAccent.Purple,
                onClick = { choose(onChooseCollections) },
                modifier = Modifier.testTag("tb_place_collections")
            )
            if (place.hasPosition) {
                AppDropdownMenuItem(
                    text = stringResource(R.string.tripbook_show_on_map),
                    icon = Icons.Filled.Place,
                    accent = AppMenuAccent.Green,
                    onClick = { choose(actions.onShowOnMap) },
                    modifier = Modifier.testTag("tb_place_show_on_map")
                )
            }
            place.point?.let { point ->
                AppDropdownMenuItem(
                    text = stringResource(R.string.tripbook_open_in_maps),
                    icon = Icons.Filled.Map,
                    accent = AppMenuAccent.Green,
                    onClick = { choose { context.openInMaps(point.latitude, point.longitude, place.name) } }
                )
            }
            place.link?.takeIf { it.isNotBlank() }?.let { link ->
                AppDropdownMenuItem(
                    text = stringResource(R.string.tripbook_open_link),
                    icon = Icons.Filled.Link,
                    accent = AppMenuAccent.Blue,
                    onClick = { choose { context.openOutside(link.toUri()) } }
                )
            }
            place.sourceUrl?.takeIf { it.isNotBlank() && it != place.link }?.let { source ->
                AppDropdownMenuItem(
                    text = stringResource(R.string.tripbook_open_source),
                    icon = Icons.Filled.Link,
                    accent = AppMenuAccent.Blue,
                    onClick = { choose { context.openOutside(source.toUri()) } }
                )
            }
            AppDropdownMenuItem(
                text = stringResource(R.string.tripbook_delete_place),
                icon = Icons.Filled.Delete,
                isDestructive = true,
                onClick = { choose(onDelete) },
                modifier = Modifier.testTag("tb_place_delete")
            )
        }
    }
}

@Composable
private fun Facts(item: PlaceItem, visits: List<PlaceVisit>, actions: PlaceActions) {
    val place = item.place
    val context = LocalContext.current
    AttributePanel {
        val travel = item.travel
        val travelText = travel?.let { travelText(it) }
        if (travelText != null || travel?.isPending == true) {
            AttributeRow(
                icon = Icons.Filled.DirectionsCar,
                label = stringResource(R.string.tripbook_from_home),
                restShape = ExpressiveShape.Cookie,
                trailing = place.point?.let { point ->
                    {
                        IconButton(onClick = { context.openInMaps(point.latitude, point.longitude, place.name) }) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, stringResource(R.string.tripbook_open_in_maps))
                        }
                    }
                }
            ) { FactText(travelText ?: stringResource(R.string.tripbook_working_it_out)) }
        }
        AttributeRow(
            icon = Icons.Filled.Star,
            label = stringResource(R.string.tripbook_your_rating),
            restShape = ExpressiveShape.Flower,
            trailing = { }
        ) { RatingInput(place.rating, actions.onRate) }
        // The last visit: the older ones are in their trips.
        val visit = visits.maxByOrNull { it.date.orEmpty() }
        val visitedText = stringResource(R.string.tripbook_visited)
        AttributeRow(
            icon = Icons.Filled.CheckCircle,
            // The trip of the visit is the value, and then the label says the rest.
            label = if (!place.isVisited || visit == null) stringResource(R.string.tripbook_status)
                else listOfNotNull(visitedText, visit.date?.let(::dateText)).joinToString(" · "),
            restShape = ExpressiveShape.Burst,
            trailing = {
                Switch(
                    checked = place.isVisited,
                    onCheckedChange = actions.onVisitedChange,
                    modifier = Modifier.semantics { contentDescription = visitedText }.testTag("tb_place_visited")
                )
            }
        ) {
            FactText(
                when {
                    !place.isVisited -> stringResource(R.string.tripbook_planned)
                    visit != null -> visit.tripName
                    else -> visitedText
                }
            )
        }
    }
}

@Composable
private fun FactText(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

/** Five stars to touch; the one that is set takes the rating away. */
@Composable
fun RatingInput(rating: Int?, onRate: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier) {
        (1..STARS).forEach { star ->
            val isOn = star <= (rating ?: 0)
            val spoken = pluralStringResource(R.plurals.tripbook_stars, star, star)
            IconButton(
                onClick = { onRate(star) },
                modifier = Modifier
                    .size(width = 40.dp, height = 48.dp)
                    .semantics {
                        contentDescription = spoken
                        selected = star == rating
                    }
                    .testTag("tb_star_$star")
            ) {
                Icon(
                    imageVector = if (isOn) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = null,
                    tint = if (isOn) starColor() else MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

@Composable
private fun CollectionLabel(name: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .widthIn(max = 280.dp)
    ) {
        Icon(
            Icons.Outlined.Folder,
            contentDescription = stringResource(R.string.tripbook_collection),
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(14.dp)
        )
        Text(
            name,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer
        )
    }
}

private const val STARS = 5
private val PHOTO_HEIGHT = 288.dp

/** With the clock over it. */
private val BAR_HEIGHT = 96.dp

/** On a wide screen the text does not go from side to side. */
private val MAX_WIDTH = 720.dp

@ThemePreviews
@Composable
private fun PlaceDetailContentPreview() = AppTheme {
    PlaceDetailContent(
        item = PreviewData.visited,
        visits = PreviewData.state.visitsTo(PreviewData.visited.id),
        collections = PreviewData.state.library.collections,
        images = null,
        actions = PlaceActions(
            onEdit = {}, onVisitedChange = {}, onRate = {}, onDescriptionChange = { _, _ -> }, onDelete = {},
            onCollectionChange = { _, _ -> }, onNewCollection = {}, onShowOnMap = {},
            photos = PlacePhotoActions(
                onAdd = {}, onSetCover = {}, onMove = { _, _ -> }, onSetCaption = { _, _, _ -> }, onDelete = {}
            )
        ),
        onBackClick = {}
    )
}
