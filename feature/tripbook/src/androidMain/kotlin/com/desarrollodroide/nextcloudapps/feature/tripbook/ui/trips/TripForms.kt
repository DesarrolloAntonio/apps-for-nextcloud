package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.trips

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.matching
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.CategoryMark
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.DeletedWhileWriting
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.dateRangeText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.jsonSaver
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.name
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.shortText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.style
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.styleOf
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.tooLong
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map.LocationPicker
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map.PlaceMiniMap
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map.point
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.ImportStep
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places.AppChip
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppSearchField
import com.desarrollodroide.nextcloudapps.feature.ui.components.DiscardChangesDialog
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import com.desarrollodroide.nextcloudapps.model.tripbook.BuiltInCategory
import com.desarrollodroide.nextcloudapps.model.tripbook.GeoPoint
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceFilter
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceSort
import com.desarrollodroide.nextcloudapps.model.tripbook.StopDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDay
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDetails
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripStop
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookLimits
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** The name and the dates of a trip, new or not. The dates can be left out: then they are the ones of the photos. */
@Composable
fun TripFormSheet(
    draft: TripDraft,
    onDismiss: () -> Unit,
    /** It has been deleted elsewhere, and it is still here because the user is writing. */
    isGone: Boolean = false,
    /** Null for a trip that is there already. */
    onImport: ((TripDraft, ImportStep) -> Unit)? = null,
    /** What is written and what it started from. */
    onSave: (draft: TripDraft, before: TripDraft) -> Unit,
) {
    // The trip can change underneath while this is open.
    val before = rememberSaveable(saver = jsonSaver(TripDraft.serializer())) { draft }
    var name by rememberSaveable { mutableStateOf(draft.name) }
    var start by rememberSaveable { mutableStateOf(draft.startDate) }
    var end by rememberSaveable { mutableStateOf(draft.endDate) }
    var isChoosingDates by rememberSaveable { mutableStateOf(false) }
    val isNew = draft.id == null
    val written = before.copy(name = name, startDate = start, endDate = end)
    FormSheet(
        title = stringResource(if (isNew) R.string.tripbook_new_trip else R.string.tripbook_edit_trip),
        confirmText = stringResource(if (isNew) UiR.string.common_create else UiR.string.common_save),
        canSave = name.isNotBlank() && name.length <= TripbookLimits.NAME,
        saveTag = "tb_trip_save",
        isGone = isGone,
        hasChanges = written != before,
        onDismiss = onDismiss,
        onSave = { onSave(written, before) }
    ) {
        NameField(name, { name = it }, "tb_trip_name")
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = { isChoosingDates = true },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(1f).heightIn(min = 56.dp).testTag("tb_trip_dates")
            ) {
                Icon(Icons.Filled.DateRange, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(
                    dateRangeText(start, end) ?: stringResource(R.string.tripbook_choose_dates),
                    modifier = Modifier.padding(start = 10.dp)
                )
            }
            if (start != null || end != null) {
                IconButton(onClick = {
                    start = null
                    end = null
                }) { Icon(Icons.Filled.Close, stringResource(R.string.tripbook_remove_dates)) }
            }
        }
        if (onImport != null) {
            Text(
                stringResource(R.string.tripbook_or_from_photos),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ImportSources(onChoose = { onImport(written, it) })
        }
    }
    if (isChoosingDates) {
        DateRangeDialog(start, end, onDismiss = { isChoosingDates = false }) { from, to ->
            isChoosingDates = false
            start = from
            end = to
        }
    }
}

/** A single day is the same start and end. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateRangeDialog(start: String?, end: String?, onDismiss: () -> Unit, onChoose: (String, String) -> Unit) {
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = start?.toMillis(), initialSelectedEndDateMillis = end?.toMillis()
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedStartDateMillis != null,
                onClick = {
                    val from = state.selectedStartDateMillis ?: return@TextButton
                    onChoose(from.toDate(), (state.selectedEndDateMillis ?: from).toDate())
                }
            ) { Text(stringResource(R.string.tripbook_use_dates)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) } }
    ) {
        DateRangePicker(
            state = state,
            title = {
                Text(stringResource(R.string.tripbook_dates_of_the_trip), Modifier.padding(start = 24.dp, top = 16.dp))
            },
            modifier = Modifier.weight(1f)
        )
    }
}

/** The picker speaks in midnights of UTC. */
private fun String.toMillis(): Long? = runCatching { LocalDate.parse(this).toEpochDays() * MILLIS_PER_DAY }.getOrNull()

private fun Long.toDate(): String = LocalDate.fromEpochDays((this / MILLIS_PER_DAY).toInt()).toString()

private const val MILLIS_PER_DAY = 86_400_000L

/** A stop, new or not. One with photos is where and when they were taken: there it only has a name, a place and a note. */
@Composable
fun StopFormSheet(
    draft: StopDraft,
    stop: TripStop?,
    trip: TripDetails,
    places: List<PlaceItem>,
    onDismiss: () -> Unit,
    isGone: Boolean = false,
    /** What is written and what it started from. */
    onSave: (draft: StopDraft, before: StopDraft) -> Unit,
) {
    val before = rememberSaveable(saver = jsonSaver(StopDraft.serializer())) { draft }
    var name by rememberSaveable { mutableStateOf(draft.name) }
    var date by rememberSaveable { mutableStateOf(draft.date) }
    var placeId by rememberSaveable { mutableStateOf(draft.placeId) }
    var note by rememberSaveable { mutableStateOf(draft.note) }
    var latitude by rememberSaveable { mutableStateOf(draft.latitude) }
    var longitude by rememberSaveable { mutableStateOf(draft.longitude) }
    var isChoosingPlace by rememberSaveable { mutableStateOf(false) }
    var isChoosingPoint by rememberSaveable { mutableStateOf(false) }
    val hasPhotos = stop?.photos?.isNotEmpty() == true
    val place = places.firstOrNull { it.id == placeId }
    val pin = latitude?.let { lat -> longitude?.let { GeoPoint(lat, it) } }
    val written = before.copy(
        name = name, date = date, placeId = placeId, note = note, latitude = latitude, longitude = longitude
    )

    FormSheet(
        title = stringResource(if (draft.id == null) R.string.tripbook_new_stop else R.string.tripbook_edit_stop),
        confirmText = stringResource(UiR.string.common_save),
        // Without anything it would not be a stop: the trip would not show it.
        canSave = (name.isNotBlank() || place != null || pin != null || hasPhotos) &&
            name.length <= TripbookLimits.NAME && note.length <= TripbookLimits.TEXT,
        saveTag = "tb_stop_save",
        isGone = isGone,
        hasChanges = written != before,
        onDismiss = onDismiss,
        onSave = { onSave(written, before) }
    ) {
        NameField(name, { name = it }, "tb_stop_name")
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = { isChoosingPlace = true },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.weight(1f).heightIn(min = 56.dp).testTag("tb_stop_place")
            ) {
                Icon(Icons.Filled.Place, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(
                    place?.place?.name ?: stringResource(R.string.tripbook_choose_from_places),
                    modifier = Modifier.padding(start = 10.dp)
                )
            }
            if (place != null) {
                IconButton(onClick = { placeId = null }) {
                    Icon(Icons.Filled.Close, stringResource(R.string.tripbook_remove_place))
                }
            }
        }
        if (!hasPhotos) {
            DayChoice(trip.days, date) { date = it }
            // Where it is comes from the place when it has one.
            if (place?.place?.hasPosition != true) {
                if (pin == null) {
                    OutlinedButton(onClick = { isChoosingPoint = true }) {
                        Icon(Icons.Filled.AddLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(stringResource(R.string.tripbook_choose_on_map), Modifier.padding(start = 8.dp))
                    }
                } else {
                    PlaceMiniMap(
                        point = pin,
                        name = name,
                        style = styleOf(BuiltInCategory.GENERAL),
                        isVisited = false,
                        clickLabel = stringResource(R.string.tripbook_choose_on_map),
                        onClick = { isChoosingPoint = true },
                        modifier = Modifier.fillMaxWidth().height(120.dp)
                    )
                }
            }
        }
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text(stringResource(R.string.tripbook_notes)) },
            supportingText = tooLong(note, TripbookLimits.TEXT),
            isError = note.length > TripbookLimits.TEXT,
            minLines = 3,
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().testTag("tb_stop_note")
        )
    }
    if (isChoosingPlace) {
        PlaceChooserSheet(places, onDismiss = { isChoosingPlace = false }) {
            isChoosingPlace = false
            placeId = it
        }
    }
    if (isChoosingPoint) {
        LocationPicker(
            initial = pin,
            nearby = trip.stops.mapNotNull { it.position }.ifEmpty { places.mapNotNull { it.place.point } },
            style = styleOf(BuiltInCategory.GENERAL),
            onDismiss = { isChoosingPoint = false },
            onChoose = {
                isChoosingPoint = false
                latitude = it.latitude
                longitude = it.longitude
            }
        )
    }
}

@Composable
private fun DayChoice(days: List<TripDay>, date: String?, onChange: (String?) -> Unit) {
    val dated = days.filter { it.date != null }
    if (dated.isEmpty()) return
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
    ) {
        dated.forEach { day ->
            AppChip(
                text = stringResource(R.string.tripbook_day_and_date, day.number, day.shortText()),
                selected = day.date == date,
                onClick = { onChange(day.date.takeIf { it != date }) }
            )
        }
    }
}

/** The places of the user, to say that a stop was at one of them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaceChooserSheet(places: List<PlaceItem>, onDismiss: () -> Unit, onChoose: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(places, query) { places.matching(PlaceFilter(query = query, sort = PlaceSort.NAME)) }
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(Modifier.exposeTestTags().padding(horizontal = 16.dp)) {
            AppSearchField(query, { query = it }, stringResource(R.string.tripbook_search_places))
            LazyColumn(Modifier.navigationBarsPadding().padding(top = 8.dp)) {
                items(shown, key = { it.id }) { item ->
                    ListItem(
                        headlineContent = { Text(item.place.name) },
                        supportingContent = {
                            Text(item.place.locationText?.takeIf { it.isNotBlank() } ?: item.category.name())
                        },
                        leadingContent = { CategoryMark(item.category.style) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onChoose(item.id) }
                            .testTag("tb_choose_${item.id}")
                    )
                }
            }
        }
    }
}

/** A long text in Markdown: the notes of a day. */
@Composable
fun NoteDialog(
    title: String,
    text: String,
    onDismiss: () -> Unit,
    maxLength: Int = TripbookLimits.TEXT,
    /** What it is of has been deleted elsewhere: there is nowhere to save it. */
    isGone: Boolean = false,
    onSave: (text: String, before: String) -> Unit,
) {
    val before = rememberSaveable { text }
    var written by rememberSaveable { mutableStateOf(text) }
    var isAsking by rememberSaveable { mutableStateOf(false) }
    val leave = { if (written == before) onDismiss() else isAsking = true }
    AlertDialog(
        onDismissRequest = leave,
        modifier = Modifier.exposeTestTags().imePadding(),
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isGone) DeletedWhileWriting()
                OutlinedTextField(
                    value = written,
                    onValueChange = { written = it },
                    supportingText = tooLong(written, maxLength),
                    isError = written.length > maxLength,
                    minLines = 5,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().testTag("tb_note")
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(written, before) },
                enabled = !isGone && written.length <= maxLength,
                modifier = Modifier.testTag("tb_note_save")
            ) { Text(stringResource(UiR.string.common_save)) }
        },
        dismissButton = { TextButton(onClick = leave) { Text(stringResource(UiR.string.common_cancel)) } }
    )
    if (isAsking) DiscardChangesDialog(onKeepEditing = { isAsking = false }, onDiscard = onDismiss)
}

@Composable
private fun NameField(value: String, onChange: (String) -> Unit, testTag: String) = OutlinedTextField(
    value = value,
    onValueChange = onChange,
    label = { Text(stringResource(R.string.tripbook_name)) },
    supportingText = tooLong(value, TripbookLimits.NAME),
    isError = value.length > TripbookLimits.NAME,
    singleLine = true,
    shape = RoundedCornerShape(16.dp),
    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    modifier = Modifier.fillMaxWidth().testTag(testTag)
)

/** A sheet with something to save. With [hasChanges] it does not go away by touching outside: it asks. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FormSheet(
    title: String,
    confirmText: String,
    canSave: Boolean,
    saveTag: String,
    hasChanges: Boolean,
    isGone: Boolean,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    var isAsking by rememberSaveable { mutableStateOf(false) }
    val mustAsk by rememberUpdatedState(hasChanges)
    val scope = rememberCoroutineScope()
    // The same one always: with another the sheet would start again.
    val canChange = remember {
        { value: SheetValue ->
            val isLeaving = value == SheetValue.Hidden && mustAsk
            if (isLeaving) isAsking = true
            !isLeaving
        }
    }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = canChange)
    ModalBottomSheet(
        onDismissRequest = {
            if (mustAsk) {
                isAsking = true
                scope.launch { sheet.show() }
            } else {
                onDismiss()
            }
        },
        sheetState = sheet,
        sheetGesturesEnabled = !hasChanges
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .exposeTestTags()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = onSave, enabled = canSave && !isGone, modifier = Modifier.testTag(saveTag)) { Text(confirmText) }
            }
            if (isGone) DeletedWhileWriting()
            content()
        }
    }
    if (isAsking) DiscardChangesDialog(onKeepEditing = { isAsking = false }, onDiscard = onDismiss)
}
