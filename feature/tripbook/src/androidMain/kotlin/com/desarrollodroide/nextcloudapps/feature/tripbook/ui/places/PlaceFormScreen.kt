package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.CategoryMark
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.PreviewData
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.growingWithText
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.name
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.style
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map.LocationPicker
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.map.PlaceMiniMap
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models.PlaceFormUiState
import com.desarrollodroide.nextcloudapps.feature.ui.components.DiscardChangesDialog
import com.desarrollodroide.nextcloudapps.feature.ui.components.FormError
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.text.asString
import com.desarrollodroide.nextcloudapps.feature.ui.theme.AppTheme
import com.desarrollodroide.nextcloudapps.feature.ui.theme.ThemePreviews
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.tripbook.BuiltInCategory
import com.desarrollodroide.nextcloudapps.model.tripbook.CategoryLook
import com.desarrollodroide.nextcloudapps.model.tripbook.FoundLocation
import com.desarrollodroide.nextcloudapps.model.tripbook.GeoPoint
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoSuggestion
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCategory
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCollection
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.toDraft
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What the form of a place needs from outside. */
data class PlaceFormActions(
    val onEdit: ((PlaceDraft) -> PlaceDraft) -> Unit,
    val onTagText: (String) -> Unit,
    val onAddTag: (String) -> Unit,
    val onRemoveTag: (String) -> Unit,
    val onToggleCollection: (String) -> Unit,
    /** The category and, if it is not new, what it was. */
    val onSaveCategory: (category: PlaceCategory, before: PlaceCategory?) -> Unit,
    val onDeleteCategory: (String) -> Unit,
    val onNewCollection: (PlaceCollection) -> Unit,
    val onSave: () -> Unit,
    val onClose: () -> Unit,
    val onFillIn: () -> Unit,
    val onStopFillingIn: () -> Unit,
    val onToggleSuggestion: (PhotoSuggestion) -> Unit,
    val onFindLocations: () -> Unit,
    val onChooseLocation: (FoundLocation) -> Unit,
    val onCloseLocations: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaceFormScreen(
    form: PlaceFormUiState,
    /** Where the other places are, to open the map somewhere that makes sense. */
    nearby: List<GeoPoint>,
    actions: PlaceFormActions,
) {
    var isAskingToDiscard by rememberSaveable { mutableStateOf(false) }
    var isChoosingPoint by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val close = { if (form.hasChanges && form.savedId == null) isAskingToDiscard = true else actions.onClose() }
    BackHandler(onBack = close)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        val title = if (form.isNew) R.string.tripbook_new_place else R.string.tripbook_edit_place
                        Text(stringResource(title), fontWeight = FontWeight.Bold)
                    },
                    navigationIcon = {
                        TopBarButton(Icons.Filled.Close, stringResource(UiR.string.common_close), close)
                    },
                    actions = {
                        Button(
                            onClick = actions.onSave,
                            enabled = form.canSave,
                            modifier = Modifier.padding(end = 8.dp).testTag("tb_place_save")
                        ) { Text(stringResource(UiR.string.common_save)) }
                    }
                )
                // Beside the button, and not in the form: this one can be anywhere in it when they touch "Save".
                form.error?.let { FormError(it.asString(), Modifier.testTag("tb_place_error")) }
            }
        }
    ) { padding ->
        if (!form.isReady) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.widthIn(max = 640.dp).padding(top = 8.dp, bottom = 32.dp)
            ) {
                FormFields(form, actions, onChoosePoint = {
                    // Or the keyboard would be waiting behind the map.
                    focus.clearFocus()
                    isChoosingPoint = true
                })
            }
        }
    }

    if (isChoosingPoint) {
        LocationPicker(
            initial = form.draft.point,
            nearby = nearby,
            style = form.look.style,
            onDismiss = { isChoosingPoint = false },
            onChoose = { point ->
                isChoosingPoint = false
                actions.onEdit { it.copy(latitude = point.latitude, longitude = point.longitude) }
            }
        )
    }
    form.locations?.let { LocationsDialog(it, actions.onChooseLocation, actions.onCloseLocations) }
    if (isAskingToDiscard) {
        DiscardChangesDialog(
            onKeepEditing = { isAskingToDiscard = false },
            onDiscard = {
                isAskingToDiscard = false
                actions.onClose()
            }
        )
    }
}

private val PlaceDraft.point: GeoPoint?
    get() {
        val lat = latitude ?: return null
        val lon = longitude ?: return null
        return GeoPoint(lat, lon)
    }

private const val SHOWN_DUPLICATES = 3

/** The category that is chosen, or the general one if it has been deleted since. */
private val PlaceFormUiState.look: CategoryLook
    get() = looks.firstOrNull { it.key == draft.category } ?: CategoryLook(BuiltInCategory.GENERAL, null)

private val PlaceFormUiState.looks: List<CategoryLook>
    get() = BuiltInCategory.entries.map { CategoryLook(it, null) } + categories.map { CategoryLook(null, it) }

@Composable
private fun FormFields(form: PlaceFormUiState, actions: PlaceFormActions, onChoosePoint: () -> Unit) {
    val draft = form.draft
    if (form.isNew) FillInCard(form, actions)
    if (form.duplicates.isNotEmpty()) {
        Text(
            stringResource(R.string.tripbook_may_have_it, form.duplicates.take(SHOWN_DUPLICATES).joinToString { it.place.name }),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.testTag("tb_place_duplicates")
        )
    }
    if (form.suggestions.isNotEmpty()) Suggestions(form, actions.onToggleSuggestion)
    if (!form.isNew) FormField(
        value = draft.name,
        label = stringResource(R.string.tripbook_name),
        onValueChange = { text -> actions.onEdit { it.copy(name = text) } },
        testTag = "tb_place_name"
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FormField(
            value = draft.locationText,
            label = stringResource(R.string.tripbook_location),
            onValueChange = { text -> actions.onEdit { it.copy(locationText = text) } },
            testTag = "tb_place_location",
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Search),
            onSearch = actions.onFindLocations,
            trailing = if (draft.locationText.isBlank()) null else {
                {
                    if (form.isFindingLocations) CircularProgressIndicator(Modifier.size(24.dp))
                    else IconButton(onClick = actions.onFindLocations, modifier = Modifier.testTag("tb_find_location")) {
                        Icon(Icons.Filled.Search, stringResource(R.string.tripbook_find_address))
                    }
                }
            }
        )
        val point = draft.point
        if (point == null) {
            OutlinedButton(onClick = onChoosePoint, modifier = Modifier.testTag("tb_place_point")) {
                Icon(Icons.Filled.AddLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.tripbook_choose_on_map), modifier = Modifier.padding(start = 8.dp))
            }
        } else {
            PlaceMiniMap(
                point = point,
                name = draft.name,
                style = form.look.style,
                isVisited = draft.status == PlaceStatus.VISITED,
                clickLabel = stringResource(R.string.tripbook_choose_on_map),
                onClick = onChoosePoint,
                modifier = Modifier.fillMaxWidth().height(140.dp).testTag("tb_place_point")
            )
            TextButton(onClick = { actions.onEdit { it.copy(latitude = null, longitude = null) } }) {
                Text(stringResource(R.string.tripbook_remove_from_map))
            }
        }
    }
    CategoryChoice(form, actions)
    StatusChoice(draft.status) { status -> actions.onEdit { it.copy(status = status) } }
    Column {
        FormLabel(stringResource(R.string.tripbook_your_rating))
        RatingInput(
            rating = draft.rating,
            onRate = { star -> actions.onEdit { it.copy(rating = star.takeIf { new -> new != it.rating }) } }
        )
    }
    FormField(
        value = draft.description,
        label = stringResource(R.string.tripbook_notes),
        onValueChange = { text -> actions.onEdit { it.copy(description = text) } },
        testTag = "tb_place_description",
        minLines = 4
    )
    FormField(
        value = draft.link,
        label = stringResource(R.string.tripbook_link),
        onValueChange = { text -> actions.onEdit { it.copy(link = text) } },
        testTag = "tb_place_link",
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false)
    )
    TagsField(form, actions)
    CollectionsField(form, actions)
}

@Composable
private fun FormField(
    value: String,
    label: String,
    onValueChange: (String) -> Unit,
    testTag: String,
    minLines: Int = 1,
    keyboard: KeyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    onSearch: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = minLines == 1,
        minLines = minLines,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = keyboard,
        keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
        trailingIcon = trailing,
        modifier = Modifier.fillMaxWidth().testTag(testTag)
    )
}

@Composable
private fun FormLabel(text: String) = Text(
    text,
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(horizontal = 4.dp)
)

@Composable
private fun CategoryChoice(form: PlaceFormUiState, actions: PlaceFormActions) {
    // The category that is open in its dialog; one without an id is a new one.
    var editedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = form.look
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FormLabel(stringResource(R.string.tripbook_category))
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            form.looks.forEach { look ->
                val isOn = look.key == selected.key
                CategoryOption(
                    name = look.name(),
                    isSelected = isOn,
                    onClick = { actions.onEdit { it.copy(category = look.key) } },
                    modifier = Modifier.testTag("tb_category_${look.key}")
                ) { CategoryMark(look.style) }
            }
            CategoryOption(
                name = stringResource(R.string.tripbook_new_category),
                isSelected = false,
                onClick = { editedId = "" },
                modifier = Modifier.testTag("tb_category_new")
            ) { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(40.dp).padding(8.dp)) }
        }
        selected.custom?.let { category ->
            TextButton(onClick = { editedId = category.id }) {
                Text(stringResource(R.string.tripbook_edit_category))
            }
        }
    }
    val edited = editedId?.let { id -> form.categories.firstOrNull { it.id == id } ?: PlaceCategory() }
    if (edited != null) {
        CategoryDialog(
            category = edited,
            onDismiss = { editedId = null },
            onSave = { category, before ->
                editedId = null
                actions.onSaveCategory(category, before.takeIf { it.id.isNotEmpty() })
            },
            onDelete = if (edited.id.isEmpty()) null else {
                {
                    editedId = null
                    actions.onDeleteCategory(edited.id)
                }
            }
        )
    }
}

@Composable
private fun CategoryOption(
    name: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    mark: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .width(76.dp.growingWithText())
            .clip(RoundedCornerShape(20.dp))
            .background(if (isSelected) colors.primaryContainer else colors.background)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp)
    ) {
        mark()
        Text(
            name,
            style = MaterialTheme.typography.labelMedium,
            color = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatusChoice(status: PlaceStatus, onChange: (PlaceStatus) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        PlaceStatus.entries.forEachIndexed { index, option ->
            val isVisited = option == PlaceStatus.VISITED
            SegmentedButton(
                selected = status == option,
                onClick = { onChange(option) },
                shape = SegmentedButtonDefaults.itemShape(index, PlaceStatus.entries.size),
                icon = {
                    Icon(
                        if (isVisited) Icons.Filled.CheckCircle else Icons.Filled.Bookmark,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                modifier = Modifier.testTag("tb_status_${option.name.lowercase()}")
            ) { Text(stringResource(if (isVisited) R.string.tripbook_visited else R.string.tripbook_planned)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagsField(form: PlaceFormUiState, actions: PlaceFormActions) {
    val written = form.tagText
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = written,
            onValueChange = actions.onTagText,
            label = { Text(stringResource(UiR.string.common_tags)) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { actions.onAddTag(written) }),
            trailingIcon = if (written.isBlank()) null else {
                {
                    TopBarButton(Icons.Filled.Add, stringResource(UiR.string.common_add), onClick = { actions.onAddTag(written) })
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("tb_place_tag")
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            form.draft.tags.forEach { tag ->
                InputChip(
                    selected = true,
                    onClick = { actions.onRemoveTag(tag) },
                    label = { Text(tag) },
                    trailingIcon = {
                        Icon(
                            Icons.Filled.Close,
                            stringResource(UiR.string.common_remove),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
            }
            val used = form.draft.tags.map { it.lowercase() }.toSet()
            form.knownTags
                .filter { it.lowercase() !in used && it.contains(written.trim(), ignoreCase = true) }
                .take(MAX_SUGGESTIONS)
                .forEach { tag -> SuggestionChip(onClick = { actions.onAddTag(tag) }, label = { Text(tag) }) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CollectionsField(form: PlaceFormUiState, actions: PlaceFormActions) {
    var isCreating by rememberSaveable { mutableStateOf(false) }
    var isChoosing by rememberSaveable { mutableStateOf(false) }
    Column {
        FormLabel(stringResource(R.string.tripbook_collections))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Only the ones it is in: all of them can be a hundred.
            form.collections.filter { it.id in form.draft.collectionIds }.forEach { item ->
                AppChip(
                    text = item.collection.name,
                    selected = true,
                    onClick = { actions.onToggleCollection(item.id) },
                    icon = Icons.Outlined.Folder
                )
            }
            AssistChip(
                onClick = { if (form.collections.isEmpty()) isCreating = true else isChoosing = true },
                label = {
                    Text(
                        stringResource(
                            if (form.collections.isEmpty()) R.string.tripbook_new_collection
                            else R.string.tripbook_choose_collections
                        )
                    )
                },
                leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                modifier = Modifier.testTag("tb_choose_collections")
            )
        }
    }
    if (isChoosing) {
        CollectionPickerSheet(
            collections = form.collections,
            chosen = form.draft.collectionIds,
            onToggle = actions.onToggleCollection,
            onNewCollection = { isCreating = true },
            onDismiss = { isChoosing = false }
        )
    }
    if (isCreating) {
        CollectionDialog(PlaceCollection(), onDismiss = { isCreating = false }) { collection, _ ->
            isCreating = false
            actions.onNewCollection(collection)
        }
    }
}

private const val MAX_SUGGESTIONS = 8

@ThemePreviews
@Composable
private fun PlaceFormScreenPreview() = AppTheme {
    val draft = PreviewData.visited.toDraft()
    PlaceFormScreen(
        form = PlaceFormUiState(
            isReady = true, draft = draft, original = draft, collections = PreviewData.state.library.collections,
            error = UiMessage.PLACE_LINK_NOT_VALID.text()
        ),
        nearby = emptyList(),
        actions = PlaceFormActions(
            onEdit = {}, onTagText = {}, onAddTag = {}, onRemoveTag = {}, onToggleCollection = {},
            onSaveCategory = { _, _ -> }, onDeleteCategory = {}, onNewCollection = {}, onSave = {}, onClose = {},
            onFillIn = {}, onStopFillingIn = {}, onToggleSuggestion = {}, onFindLocations = {}, onChooseLocation = {},
            onCloseLocations = {}
        )
    )
}
