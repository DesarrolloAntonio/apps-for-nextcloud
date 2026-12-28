package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.places

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.CATEGORY_COLORS
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.CATEGORY_ICONS
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.CategoryMark
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.styleOf
import com.desarrollodroide.nextcloudapps.feature.tripbook.ui.common.tooLong
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenu
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppDropdownMenuItem
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppMenuAccent
import com.desarrollodroide.nextcloudapps.feature.ui.components.AppSearchField
import com.desarrollodroide.nextcloudapps.feature.ui.components.ConfirmDeleteDialog
import com.desarrollodroide.nextcloudapps.feature.ui.components.NameDialog
import com.desarrollodroide.nextcloudapps.feature.ui.components.TopBarButton
import com.desarrollodroide.nextcloudapps.feature.ui.components.exposeTestTags
import com.desarrollodroide.nextcloudapps.model.tripbook.CollectionItem
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCategory
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCollection
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookLimits
import com.desarrollodroide.nextcloudapps.model.tripbook.named
import com.desarrollodroide.nextcloudapps.tripbook.R
import com.desarrollodroide.nextcloudapps.ui.R as UiR

/** What can be done with the collection that is open. */
@Composable
fun CollectionMenu(onSeeOnMap: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    var isOpen by remember { mutableStateOf(false) }
    val choose = { action: () -> Unit ->
        isOpen = false
        action()
    }
    Box {
        TopBarButton(
            Icons.Filled.MoreVert,
            stringResource(UiR.string.common_more_options),
            onClick = { isOpen = true },
            modifier = Modifier.testTag("tb_collection_menu")
        )
        AppDropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            AppDropdownMenuItem(
                text = stringResource(R.string.tripbook_see_on_map),
                icon = Icons.Filled.Map,
                accent = AppMenuAccent.Green,
                onClick = { choose(onSeeOnMap) },
                modifier = Modifier.testTag("tb_collection_map")
            )
            AppDropdownMenuItem(
                text = stringResource(UiR.string.common_rename),
                icon = Icons.Filled.Edit,
                accent = AppMenuAccent.Blue,
                onClick = { choose(onEdit) }
            )
            AppDropdownMenuItem(
                text = stringResource(UiR.string.common_delete),
                icon = Icons.Filled.Delete,
                isDestructive = true,
                onClick = { choose(onDelete) }
            )
        }
    }
}

/** The collections a place is in, to be ticked. With a search: there can be a hundred of them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionPickerSheet(
    collections: List<CollectionItem>,
    chosen: List<String>,
    onToggle: (String) -> Unit,
    onNewCollection: () -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(collections, query) { collections.named(query) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.exposeTestTags().fillMaxHeight(0.9f)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(
                    stringResource(R.string.tripbook_collections),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onNewCollection, modifier = Modifier.testTag("tb_picker_new")) {
                    Text(stringResource(R.string.tripbook_new_collection))
                }
            }
            AppSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = stringResource(R.string.tripbook_search_collections),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag("tb_picker_search")
            )
            LazyColumn(Modifier.weight(1f)) {
                items(shown, key = { it.id }) { item ->
                    val isOn = item.id in chosen
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(value = isOn, role = Role.Checkbox) { onToggle(item.id) }
                            .heightIn(min = 52.dp)
                            .padding(horizontal = 20.dp)
                            .testTag("tb_pick_${item.id}")
                    ) {
                        Checkbox(checked = isOn, onCheckedChange = null)
                        Text(item.collection.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    }
                }
            }
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().padding(20.dp).heightIn(min = 52.dp).testTag("tb_picker_done")
            ) { Text(stringResource(UiR.string.common_close)) }
        }
    }
}

/** For a new one, [collection] has no id. */
@Composable
fun CollectionDialog(
    collection: PlaceCollection,
    onDismiss: () -> Unit,
    /** What is written and what it started from. */
    onSave: (collection: PlaceCollection, before: PlaceCollection) -> Unit,
) {
    val before = remember { collection }
    val isNew = collection.id.isEmpty()
    NameDialog(
        title = stringResource(if (isNew) R.string.tripbook_new_collection else R.string.tripbook_rename_collection),
        icon = Icons.Filled.CreateNewFolder,
        label = stringResource(R.string.tripbook_name),
        emptyError = stringResource(UiR.string.message_collection_name_required),
        confirmText = stringResource(if (isNew) UiR.string.common_create else UiR.string.common_save),
        initialName = collection.name,
        inputTestTag = "tb_collection_name",
        confirmTestTag = "tb_collection_save",
        onDismiss = onDismiss,
        onConfirm = { name -> onSave(before.copy(name = name), before) }
    )
}

@Composable
fun DeleteCollectionDialog(collection: PlaceCollection, onDismiss: () -> Unit, onConfirm: () -> Unit) =
    ConfirmDeleteDialog(
        title = stringResource(R.string.tripbook_delete_collection_title, collection.name),
        text = stringResource(R.string.tripbook_delete_collection_text),
        onDismiss = onDismiss,
        onConfirm = onConfirm,
        confirmTestTag = "tb_collection_delete"
    )

/** The name, the icon and the colour of a category of the user's. For a new one, [category] has no id. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryDialog(
    category: PlaceCategory,
    onDismiss: () -> Unit,
    /** What is written and what it started from. */
    onSave: (category: PlaceCategory, before: PlaceCategory) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val before = remember { category }
    val isNew = category.id.isEmpty()
    var name by rememberSaveable { mutableStateOf(category.name) }
    var icon by rememberSaveable { mutableStateOf(category.icon.ifEmpty { CATEGORY_ICONS.keys.first() }) }
    var color by rememberSaveable { mutableStateOf(category.color.ifEmpty { CATEGORY_COLORS.keys.first() }) }
    val iconText = stringResource(R.string.tripbook_icon)
    val colorText = stringResource(R.string.tripbook_color)

    AlertDialog(
        modifier = Modifier.exposeTestTags().imePadding(),
        onDismissRequest = onDismiss,
        icon = { CategoryMark(styleOf(PlaceCategory(icon = icon, color = color)), size = 56.dp) },
        title = {
            Text(stringResource(if (isNew) R.string.tripbook_new_category else R.string.tripbook_edit_category))
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.tripbook_name)) },
                    supportingText = tooLong(name, TripbookLimits.SHORT_NAME),
                    isError = name.length > TripbookLimits.SHORT_NAME,
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("tb_category_name")
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    CATEGORY_COLORS.keys.forEachIndexed { index, option ->
                        Choice(color == option, "$colorText ${index + 1}", onClick = { color = option }) {
                            CategoryMark(styleOf(PlaceCategory(icon = icon, color = option)), size = 36.dp)
                        }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    CATEGORY_ICONS.entries.forEachIndexed { index, (option, vector) ->
                        Choice(icon == option, "$iconText ${index + 1}", onClick = { icon = option }) {
                            Icon(vector, contentDescription = null, modifier = Modifier.size(24.dp))
                        }
                    }
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(
                            stringResource(R.string.tripbook_delete_category),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(before.copy(name = name.trim(), icon = icon, color = color), before) },
                enabled = name.isNotBlank() && name.length <= TripbookLimits.SHORT_NAME,
                modifier = Modifier.testTag("tb_category_save")
            ) { Text(stringResource(if (isNew) UiR.string.common_create else UiR.string.common_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.common_cancel)) } }
    )
}

@Composable
private fun Choice(selected: Boolean, description: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(shape)
            .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = description }
    ) { content() }
}
