package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.trips

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileDownloadOff
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.MapPadding
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.NotesEditor
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.NotesEditorGuard
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.NotesSection
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.PreviewData
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.dateRangeText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.dateText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.longText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.rememberNotesEditor
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.texts
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.title
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map.MapCredit
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map.MapStatusBar
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map.STOP_PIN_HEIGHT
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map.TripMap
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.ImageAccess
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConfirmDeleteDialog
import com.desarrollodroide.nextcloudapps.feature.ui.components.EmptyContent
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.tripbook.DownloadStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem
import com.desarrollodroide.nextcloudapps.model.tripbook.StopDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDay
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDetails
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDownload
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripPhoto
import com.desarrollodroide.nextcloudapps.model.tripbook.TripStop
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/** What is open over the trip, one at a time. Ids and not rows: what they are of can change underneath. */
private class TripOverlays(
    stopForm: StopDraft? = null,
    deletedStopId: String? = null,
    dayNote: String? = null,
    photoId: String? = null,
    sheet: TripSheet? = null,
) {
    var stopForm by mutableStateOf(stopForm)
    var deletedStopId by mutableStateOf(deletedStopId)
    var dayNote by mutableStateOf(dayNote)

    /** The photos that are open and the one that was touched. */
    var photoId by mutableStateOf(photoId)
    var sheet by mutableStateOf(sheet)

    val isWriting: Boolean get() = stopForm != null || dayNote != null || sheet == TripSheet.EDIT

    companion object {
        /** Turning the phone does not close what is being written. */
        val Saver = listSaver<TripOverlays, String?>(
            save = { open ->
                listOf(
                    open.stopForm?.let { Json.encodeToString(StopDraft.serializer(), it) },
                    open.deletedStopId, open.dayNote, open.photoId, open.sheet?.name
                )
            },
            restore = { saved ->
                TripOverlays(
                    stopForm = saved[0]?.let { Json.decodeFromString(StopDraft.serializer(), it) },
                    deletedStopId = saved[1], dayNote = saved[2], photoId = saved[3],
                    sheet = saved[4]?.let(TripSheet::valueOf)
                )
            }
        )
    }
}

private enum class TripSheet { EDIT, DELETE, HIDDEN_PHOTOS, MAP, SHARE, IMPORT }

/**
 * A trip. On a phone the map goes at the top and leaves with the list; with [isWide] it stays beside it, with the notes
 * of the trip under it.
 */
@Composable
fun TripContent(
    trip: TripDetails,
    places: List<PlaceItem>,
    images: ImageAccess?,
    actions: TripActions,
    /** Null where the trip is chosen in the sidebar. */
    onBackClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    isWide: Boolean = false,
    /** Null while the trip is not kept on the device. */
    download: TripDownload? = null,
    /** It has been deleted elsewhere, and it is still here because the user is writing. */
    isGone: Boolean = false,
    /** The server knows where the user lives, and leaves it out of what is shared. */
    isHomeSet: Boolean = false,
    onWritingChange: (Boolean) -> Unit = {},
) {
    val overlays = rememberSaveable(trip.trip.id, saver = TripOverlays.Saver) { TripOverlays() }
    val notes = rememberNotesEditor(trip.trip.id)
    val isWriting = overlays.isWriting || notes.draft != null
    LaunchedEffect(isWriting) { onWritingChange(isWriting) }
    val onArrowClick = onBackClick?.let { back -> { notes.leave(back) } }
    var selectedDay by rememberSaveable(trip.trip.id) { mutableStateOf<Int?>(null) }
    // The day that was chosen can go away: its only stop has been moved.
    val day = selectedDay?.takeIf { chosen -> trip.days.any { it.number == chosen } }
    BackHandler(enabled = day != null) { selectedDay = null }

    if (isWide) {
        Row(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Itinerary(
                trip, day, { selectedDay = it }, images, download, actions, overlays, notes, isGone, onArrowClick, false,
                Modifier.weight(1f)
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .statusBarsPadding()
                    .padding(start = 4.dp, top = 12.dp, end = 20.dp, bottom = 20.dp)
            ) {
                Box(Modifier.weight(1f).clip(RoundedCornerShape(32.dp))) {
                    TripMap(trip, images, day, MapPadding(48.0, 72.0, 48.0, 40.0), Modifier.fillMaxSize())
                    MapCredit(Modifier.align(Alignment.BottomStart).padding(12.dp))
                }
                // As much as they need, up to here: the rest is for the map.
                LazyColumn(Modifier.heightIn(max = 320.dp)) { item { TripNotes(trip, notes, actions, isGone) } }
            }
        }
    } else {
        Itinerary(
            trip, day, { selectedDay = it }, images, download, actions, overlays, notes, isGone, onArrowClick, true,
            modifier
        )
    }
    NotesEditorGuard(notes)
    Overlays(trip, places, images, actions, overlays, day, isGone, isHomeSet)
}

@Composable
private fun Itinerary(
    trip: TripDetails,
    day: Int?,
    onDayChange: (Int?) -> Unit,
    images: ImageAccess?,
    download: TripDownload?,
    actions: TripActions,
    overlays: TripOverlays,
    notes: NotesEditor,
    isGone: Boolean,
    onBackClick: (() -> Unit)?,
    hasMap: Boolean,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // The chips of the list have gone under the bar: the bar has its own.
    val isPastHeader by remember { derivedStateOf { listState.firstVisibleItemIndex > HEADER_ITEMS } }
    // Before that, the title would go under the buttons.
    val titleAt = with(LocalDensity.current) { (MAP_HEIGHT - BAR_HEIGHT - 24.dp - top).toPx() }
    val isMapGone by remember(titleAt) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > titleAt }
    }
    val choose = { number: Int? ->
        onDayChange(number)
        // Its first stop at the top, or the list would stay in the middle of another day.
        if (isPastHeader) scope.launch { listState.scrollToItem(HEADER_ITEMS) }
        Unit
    }
    val shownDays = trip.days.filter { day == null || it.number == day }

    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 32.dp
            ),
            modifier = Modifier.fillMaxSize().testTag("tb_trip")
        ) {
            item(key = "map") {
                if (hasMap) MapHeader(trip, day, images) { overlays.sheet = TripSheet.MAP }
                else Spacer(Modifier.height(top + BAR_HEIGHT))
            }
            item(key = "title") { TripTitle(trip, download) }
            item(key = "days") {
                if (trip.days.size > 1) {
                    DayChips(trip.days, day, choose, Modifier.padding(vertical = 8.dp), isBesideMap = !hasMap)
                }
            }
            if (hasMap && day == null) {
                item(key = "notes") {
                    TripNotes(trip, notes, actions, isGone, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                }
            }
            if (trip.days.isEmpty()) {
                item(key = "empty") {
                    EmptyContent(
                        icon = Icons.Filled.Route,
                        title = stringResource(R.string.tripbook_empty_trip),
                        subtitle = stringResource(R.string.tripbook_empty_trip_hint),
                        actionText = stringResource(R.string.tripbook_add_stop),
                        actionIcon = Icons.Filled.Add,
                        onAction = { overlays.stopForm = StopDraft(tripId = trip.trip.id) },
                        modifier = Modifier.padding(top = 24.dp)
                    )
                }
            }
            shownDays.forEach { day(it, trip, images, actions, overlays) }
        }

        TripTopBar(trip, isMapGone || !hasMap, onBackClick, download, actions, overlays) {
            if (isPastHeader && trip.days.size > 1) {
                DayChips(trip.days, day, choose, Modifier.padding(bottom = 8.dp), isBesideMap = !hasMap)
            }
        }
    }
}

private fun LazyListScope.day(
    day: TripDay,
    trip: TripDetails,
    images: ImageAccess?,
    actions: TripActions,
    overlays: TripOverlays,
) {
    val key = day.date ?: "undated"
    item(key = "day-$key", contentType = "day") {
        DayHeader(
            day = day,
            onAddStop = { overlays.stopForm = StopDraft(tripId = trip.trip.id, date = day.date) },
            onEditNote = day.date?.let { date -> { overlays.dayNote = date } },
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp)
        )
    }
    items(day.stops.size, key = { day.stops[it].id }, contentType = { "stop" }) { index ->
        val stop = day.stops[index]
        val leg = trip.legs.firstOrNull { it.fromStopId == stop.id }
        val order = day.stops.map { it.id }
        val previous = trip.stops.getOrNull(trip.stops.indexOf(stop) - 1)
        val next = trip.stops.getOrNull(trip.stops.indexOf(stop) + 1)
        fun move(by: Int): (() -> Unit)? = if (index + by !in order.indices) null else {
            { actions.onOrderStops(order.toMutableList().apply { add(index + by, removeAt(index)) }) }
        }
        StopItem(
            stop = stop,
            dayNumber = day.number,
            leg = leg,
            isFirstOfDay = index == 0,
            isLastOfDay = index == day.stops.lastIndex,
            images = images,
            onPhotoClick = { overlays.photoId = it.id },
            onOpenPlace = actions.onOpenPlace,
            onAnswer = { yes -> stop.suggestedPlace?.let { actions.onAnswerSuggestion(stop.id, it.id, yes) } },
            menu = {
                StopMenu(
                    stop = stop,
                    onEdit = { overlays.stopForm = stop.toDraft() },
                    onMoveUp = move(-1),
                    onMoveDown = move(1),
                    onSaveAsPlace = { actions.onSaveAsPlace(stop.id) },
                    onForgetPlace = { actions.onForgetPlace(stop.id) },
                    onMergeWithPrevious = previous?.let { { actions.onMergeStops(stop.id, it.id) } },
                    onMergeWithNext = next?.let { { actions.onMergeStops(it.id, stop.id) } },
                    onDelete = { overlays.deletedStopId = stop.id }
                )
            },
            modifier = Modifier.padding(start = 16.dp, end = 12.dp).testTag("tb_stop_${stop.number}")
        )
    }
    if (day.loosePhotos.isNotEmpty()) {
        item(key = "loose-$key", contentType = "loose") {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    stringResource(R.string.tripbook_photos_without_a_stop),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PhotoRow(day.loosePhotos, images, trip.trip.name, onClick = { overlays.photoId = it.id })
            }
        }
    }
}

private fun TripStop.toDraft() = StopDraft(
    id = stop.id,
    tripId = stop.tripId,
    name = stop.name.orEmpty(),
    date = stop.date,
    placeId = place?.id,
    latitude = stop.latitude,
    longitude = stop.longitude,
    note = stop.note.orEmpty()
)

@Composable
private fun MapHeader(trip: TripDetails, day: Int?, images: ImageAccess?, onClick: () -> Unit) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding().value
    Box(Modifier.fillMaxWidth().height(MAP_HEIGHT)) {
        TripMap(
            trip = trip,
            images = images,
            day = day,
            // The buttons are at the top, and the sheet and the credit at the bottom.
            padding = MapPadding(left = 48.0, top = top + 100.0, right = 48.0, bottom = 56.0),
            isInteractive = false,
            onClick = onClick,
            modifier = Modifier.fillMaxSize()
        )
        MapCredit(Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 32.dp))
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .offset(y = 1.dp)
                .fillMaxWidth()
                .height(24.dp)
                .background(MaterialTheme.colorScheme.background, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
        )
    }
}

@Composable
private fun TripTitle(trip: TripDetails, download: TripDownload?) {
    Column(Modifier.padding(horizontal = 20.dp)) {
        Text(trip.trip.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        dateRangeText(trip.firstDate, trip.lastDate)?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        download?.let { DownloadState(it) }
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp, end = 12.dp, bottom = 8.dp)
        ) {
            trip.figures.texts().forEach { (figure, unit) ->
                Column {
                    Text(figure, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        unit,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/** That the trip is on the device, or how much of it. */
@Composable
private fun DownloadState(download: TripDownload) {
    val size = Formatter.formatShortFileSize(LocalContext.current, download.bytes)
    val percent = (download.progress * 100).toInt()
    val (icon, text) = when (download.status) {
        DownloadStatus.DOWNLOADING -> Icons.Filled.Downloading to stringResource(R.string.tripbook_downloading, percent)
        DownloadStatus.READY -> Icons.Filled.OfflinePin to stringResource(R.string.tripbook_on_this_device, size)
        DownloadStatus.INCOMPLETE -> Icons.Filled.Downloading to stringResource(R.string.tripbook_download_incomplete)
    }
    Column(Modifier.padding(top = 8.dp).testTag("tb_download_${download.status.name.lowercase()}")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        if (download.status == DownloadStatus.DOWNLOADING) {
            LinearProgressIndicator(progress = { download.progress }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        }
    }
}

@Composable
private fun TripNotes(
    trip: TripDetails,
    editor: NotesEditor,
    actions: TripActions,
    isGone: Boolean,
    modifier: Modifier = Modifier,
) = NotesSection(
    editor = editor,
    notes = trip.trip.notes.orEmpty(),
    placeholder = stringResource(R.string.tripbook_trip_notes_hint),
    emptyText = stringResource(R.string.tripbook_no_trip_notes),
    inputTestTag = "tb_trip_notes",
    onChange = actions.onNotesChange,
    modifier = modifier,
    isGone = isGone
)

/** The buttons over the map, which become a bar with the name of the trip once the map has gone. */
@Composable
private fun TripTopBar(
    trip: TripDetails,
    isBar: Boolean,
    onBackClick: (() -> Unit)?,
    download: TripDownload?,
    actions: TripActions,
    overlays: TripOverlays,
    chips: @Composable () -> Unit,
) {
    val background = MaterialTheme.colorScheme.background
    // What is under the bar cannot be seen, so it is not to be tapped either.
    val bar = if (isBar) Modifier.background(background).pointerInput(Unit) {} else Modifier
    // A finger that misses a button by little does not want the map that is behind.
    val aroundButtons = Modifier.fillMaxHeight().pointerInput(Unit) {}.padding(horizontal = 8.dp)
    Column(Modifier.fillMaxWidth().then(bar).statusBarsPadding()) {
        Row(modifier = Modifier.fillMaxWidth().height(BAR_HEIGHT)) {
            if (onBackClick != null) {
                Box(aroundButtons, contentAlignment = Alignment.Center) {
                    TopBarButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(UiR.string.common_back), onBackClick)
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                // On a tablet the title is right under the bar.
                if (isBar && onBackClick != null) {
                    Text(
                        trip.trip.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(aroundButtons, verticalAlignment = Alignment.CenterVertically) {
                TopBarButton(
                    Icons.Filled.Share, stringResource(R.string.tripbook_share_trip), { overlays.sheet = TripSheet.SHARE },
                    Modifier.testTag("tb_trip_share")
                )
                TripMenu(trip, download, actions, overlays)
            }
        }
        chips()
    }
}

@Composable
private fun TripMenu(trip: TripDetails, download: TripDownload?, actions: TripActions, overlays: TripOverlays) {
    var isOpen by remember { mutableStateOf(false) }
    fun choose(action: () -> Unit): () -> Unit = {
        isOpen = false
        action()
    }
    Box {
        TopBarButton(
            Icons.Filled.MoreVert, stringResource(UiR.string.common_more_options), { isOpen = true },
            Modifier.testTag("tb_trip_menu")
        )
        AppDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            AppDropdownMenuItem(
                stringResource(R.string.tripbook_name_and_dates), Icons.Filled.Edit,
                choose { overlays.sheet = TripSheet.EDIT }, accent = AppMenuAccent.Blue,
                modifier = Modifier.testTag("tb_trip_edit")
            )
            AppDropdownMenuItem(
                stringResource(R.string.tripbook_add_photos), Icons.Filled.AddPhotoAlternate,
                choose { overlays.sheet = TripSheet.IMPORT }, accent = AppMenuAccent.Purple,
                modifier = Modifier.testTag("tb_trip_import")
            )
            if (trip.trip.source != null) {
                AppDropdownMenuItem(
                    stringResource(R.string.tripbook_add_new_photos), Icons.Filled.Autorenew,
                    choose(actions.onAddNewPhotos), accent = AppMenuAccent.Purple,
                    modifier = Modifier.testTag("tb_trip_new_photos")
                )
            }
            if (trip.figures.photos + trip.hiddenPhotos.size > 0) {
                AppDropdownMenuItem(
                    stringResource(R.string.tripbook_reread_photos), Icons.Filled.Refresh,
                    choose(actions.onRereadPhotos), accent = AppMenuAccent.Purple,
                    modifier = Modifier.testTag("tb_trip_reread_photos")
                )
            }
            AppDropdownMenuItem(
                stringResource(R.string.tripbook_import_gpx), Icons.Filled.FileDownload, choose(actions.onImportGpx),
                accent = AppMenuAccent.Blue, modifier = Modifier.testTag("tb_trip_import_gpx")
            )
            if (trip.stops.any { it.position != null }) {
                AppDropdownMenuItem(
                    stringResource(R.string.tripbook_export_gpx), Icons.Filled.FileUpload, choose(actions.onExportGpx),
                    accent = AppMenuAccent.Blue, modifier = Modifier.testTag("tb_trip_export_gpx")
                )
            }
            if (trip.trip.coverPhotoId != null) {
                AppDropdownMenuItem(
                    stringResource(R.string.tripbook_automatic_cover), Icons.Filled.Wallpaper,
                    choose { actions.onSetCover(null) }, accent = AppMenuAccent.Purple,
                    modifier = Modifier.testTag("tb_trip_automatic_cover")
                )
            }
            if (download == null || download.status == DownloadStatus.INCOMPLETE) {
                AppDropdownMenuItem(
                    stringResource(R.string.tripbook_download), Icons.Filled.DownloadForOffline,
                    choose(actions.onDownload), accent = AppMenuAccent.Green,
                    modifier = Modifier.testTag("tb_trip_download")
                )
            }
            if (download != null) {
                AppDropdownMenuItem(
                    stringResource(R.string.tripbook_remove_download), Icons.Filled.FileDownloadOff,
                    choose(actions.onRemoveDownload), accent = AppMenuAccent.Grey,
                    modifier = Modifier.testTag("tb_trip_remove_download")
                )
            }
            if (trip.hiddenPhotos.isNotEmpty()) {
                AppDropdownMenuItem(
                    stringResource(R.string.tripbook_hidden_photos), Icons.Filled.Visibility,
                    choose { overlays.sheet = TripSheet.HIDDEN_PHOTOS }, accent = AppMenuAccent.Orange,
                    badge = "${trip.hiddenPhotos.size}"
                )
            }
            AppDropdownMenuItem(
                stringResource(R.string.tripbook_delete_trip), Icons.Filled.Delete,
                choose { overlays.sheet = TripSheet.DELETE }, isDestructive = true,
                modifier = Modifier.testTag("tb_trip_delete")
            )
        }
    }
}

@Composable
private fun Overlays(
    trip: TripDetails,
    places: List<PlaceItem>,
    images: ImageAccess?,
    actions: TripActions,
    overlays: TripOverlays,
    day: Int?,
    isGone: Boolean,
    isHomeSet: Boolean,
) {
    overlays.stopForm?.let { draft ->
        StopFormSheet(
            draft = draft,
            stop = trip.stops.firstOrNull { it.id == draft.id },
            trip = trip,
            places = places,
            onDismiss = { overlays.stopForm = null },
            isGone = isGone,
            onSave = { written, before ->
                overlays.stopForm = null
                actions.onSaveStop(written, before)
            }
        )
    }
    overlays.deletedStopId?.let { id -> trip.stops.firstOrNull { it.id == id } }?.let { stop ->
        ConfirmDeleteDialog(
            title = stringResource(R.string.tripbook_delete_title, stop.title()),
            text = stringResource(R.string.tripbook_delete_stop_text),
            onDismiss = { overlays.deletedStopId = null },
            onConfirm = {
                overlays.deletedStopId = null
                actions.onDeleteStop(stop.id)
            },
            confirmTestTag = "tb_stop_delete_confirm"
        )
    }
    overlays.dayNote?.let { date ->
        // The day can go while its note is being written: the trip is shorter now, or its only stop has been moved.
        val noted = trip.days.firstOrNull { it.date == date }
        NoteDialog(
            title = noted?.longText() ?: dateText(date),
            text = noted?.note.orEmpty(),
            onDismiss = { overlays.dayNote = null },
            isGone = isGone
        ) { text, before ->
            overlays.dayNote = null
            actions.onDayNoteChange(date, text, before)
        }
    }
    overlays.photoId?.let { id ->
        // The ones it was among, taken once: the viewer goes on with the others when one is hidden or moved.
        val group = remember(id) { groupOf(id, trip).map { it.id }.toSet() }
        val visible = trip.days.flatMap { d -> d.stops.flatMap { it.photos } + d.loosePhotos }.filter { it.id in group }
        TripPhotoViewer(visible, id, trip, images, actions, onDismiss = { overlays.photoId = null })
    }
    val close = { overlays.sheet = null }
    when (overlays.sheet) {
        TripSheet.EDIT -> TripFormSheet(
            TripDraft(trip.trip.id, trip.trip.name, trip.trip.startDate, trip.trip.endDate),
            onDismiss = close,
            isGone = isGone
        ) { written, before ->
            close()
            actions.onSaveTrip(written, before)
        }
        TripSheet.DELETE -> ConfirmDeleteDialog(
            title = stringResource(R.string.tripbook_delete_title, trip.trip.name),
            text = stringResource(R.string.tripbook_delete_trip_text),
            onDismiss = close,
            onConfirm = {
                close()
                actions.onDelete()
            },
            confirmTestTag = "tb_trip_delete_confirm"
        )
        TripSheet.HIDDEN_PHOTOS -> if (trip.hiddenPhotos.isNotEmpty()) {
            HiddenPhotosSheet(trip.hiddenPhotos, images, { actions.onHidePhoto(it, false) }, close)
        }
        TripSheet.MAP -> FullMap(trip, images, day, close)
        TripSheet.SHARE -> TripShareSheet(trip.trip.id, trip.trip.name, isHomeSet, close)
        TripSheet.IMPORT -> TripImportSheet(trip.trip.id, TripDraft(), null, onDismiss = close) { close() }
        null -> Unit
    }
}

private fun groupOf(photoId: String, trip: TripDetails): List<TripPhoto> =
    trip.stops.firstOrNull { stop -> stop.photos.any { it.id == photoId } }?.photos
        ?: trip.days.firstOrNull { day -> day.loosePhotos.any { it.id == photoId } }?.loosePhotos.orEmpty()

@Composable
private fun FullMap(trip: TripDetails, images: ImageAccess?, initialDay: Int?, onDismiss: () -> Unit) {
    var day by rememberSaveable { mutableStateOf(initialDay) }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        MapStatusBar()
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).exposeTestTags()) {
            val density = LocalDensity.current
            var barsHeight by remember { mutableStateOf(BAR_HEIGHT * 2) }
            // The highest stop has its photo above it, and that has to be below the bars too.
            val top = barsHeight + STOP_PIN_HEIGHT + 4.dp
            TripMap(trip, images, day, MapPadding(56.0, top.value.toDouble(), 56.0, 72.0), Modifier.fillMaxSize())
            Column(Modifier.onSizeChanged { barsHeight = with(density) { it.height.toDp() } }.statusBarsPadding()) {
                TopBarButton(
                    Icons.AutoMirrored.Filled.ArrowBack, stringResource(UiR.string.common_back), onDismiss,
                    Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
                if (trip.days.size > 1) DayChips(trip.days, day, { day = it })
            }
            MapCredit(
                Modifier.align(Alignment.BottomStart)
                    .padding(start = 14.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 8.dp)
            )
        }
    }
}

/** What goes before the days: the map, the title and the chips. */
private const val HEADER_ITEMS = 2
private val MAP_HEIGHT = 324.dp
private val BAR_HEIGHT = 56.dp

@ThemePreviews
@Composable
private fun TripContentPreview() = AppTheme {
    TripContent(
        trip = PreviewData.trip,
        places = PreviewData.state.library.places,
        images = null,
        actions = TripActions(
            onSaveTrip = { _, _ -> }, onNotesChange = { _, _ -> }, onDayNoteChange = { _, _, _ -> }, onDelete = {},
            onSaveStop = { _, _ -> }, onDeleteStop = {}, onOrderStops = {}, onAnswerSuggestion = { _, _, _ -> },
            onSaveAsPlace = {}, onForgetPlace = {},
            onOpenPlace = {}, onHidePhoto = { _, _ -> }, onMovePhoto = { _, _ -> }, onSetCover = {},
            onAddNewPhotos = {}, onRereadPhotos = {}, onExportGpx = {}, onImportGpx = {},
            onMergeStops = { _, _ -> }, onSplitStop = { _, _ -> }, onDownload = {}, onRemoveDownload = {}
        ),
        onBackClick = {}
    )
}
